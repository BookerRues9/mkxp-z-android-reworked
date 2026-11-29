/*
 * touchoverlay.cpp
 *
 * See touchoverlay.h. The overlay is rasterised on the CPU into one RGBA
 * image the size of the window (only when something changes: a button
 * press, a resize, the journal), uploaded as a texture and drawn with
 * alpha blending over the finished frame.
 */

#include "touchoverlay.h"

#include "gl-fun.h"
#include "gl-util.h"
#include "glstate.h"
#include "quad.h"
#include "shader.h"
#include "sharedstate.h"
#include "util/json5pp.hpp"
#include "util/debugwriter.h"

#include <SDL_image.h>
#include <SDL_ttf.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <fstream>
#include <map>
#include <sstream>
#include <vector>

extern unsigned char assets_liberation_ttf[];
extern unsigned int assets_liberation_ttf_len;

namespace TouchOverlay
{

namespace json = json5pp;

enum Type { DPAD, BUTTON, JOURNAL };

struct Control
{
	Type type = BUTTON;
	int scancode = 0;
	std::string label;
	float x = 0.5f, y = 0.5f; /* centre, fraction of the screen */
	float size = 56;          /* diameter in dp */
	int opacity = 100;        /* 0..100 */
	bool toggle = false;

	/* state */
	bool latched = false;
	int dir = 0;              /* dpad: bit 1 up, 2 down, 4 left, 8 right */
};

struct State
{
	SDL_mutex *mtx = 0;
	std::vector<Control> controls;
	bool enabled = false;
	bool gameVisible = true;
	bool autoHidden = false;
	bool sticky = false;      /* MKXPZ_TOUCH=2: never auto-hide */
	bool dirty = true;

	/* finger -> index of the control it holds (-1: none / passed through) */
	std::map<SDL_FingerID, int> fingerCtl;
	std::map<SDL_FingerID, std::pair<float, float> > fingerPos;
	bool held[SDL_NUM_SCANCODES] = {};

	/* journal */
	bool journalAvailable = false;
	bool journalOpen = false;
	std::string journalPath;   /* image file of the current page */

	/* GL side */
	TEX::ID tex;
	bool haveTex = false;
	int texW = 0, texH = 0;
	SDL_Surface *journalImg = 0;
	std::string journalImgPath;
	TTF_Font *font = 0;
	int fontPx = 0;
};

static State s;

/* ------------------------------------------------------------ keycodes */

/* The layout files store Android KeyEvent codes (shared with the Android
 * editor). */
static int androidToScancode(int k)
{
	if (k >= 29 && k <= 54)  return SDL_SCANCODE_A + (k - 29);       /* A..Z */
	if (k == 7)              return SDL_SCANCODE_0;
	if (k >= 8 && k <= 16)   return SDL_SCANCODE_1 + (k - 8);         /* 1..9 */
	if (k >= 131 && k <= 142) return SDL_SCANCODE_F1 + (k - 131);     /* F1..F12 */
	switch (k) {
	case 19: return SDL_SCANCODE_UP;
	case 20: return SDL_SCANCODE_DOWN;
	case 21: return SDL_SCANCODE_LEFT;
	case 22: return SDL_SCANCODE_RIGHT;
	case 57: return SDL_SCANCODE_LALT;
	case 58: return SDL_SCANCODE_RALT;
	case 59: return SDL_SCANCODE_LSHIFT;
	case 60: return SDL_SCANCODE_RSHIFT;
	case 61: return SDL_SCANCODE_TAB;
	case 62: return SDL_SCANCODE_SPACE;
	case 66: return SDL_SCANCODE_RETURN;
	case 67: return SDL_SCANCODE_BACKSPACE;
	case 111: return SDL_SCANCODE_ESCAPE;
	case 113: return SDL_SCANCODE_LCTRL;
	case 114: return SDL_SCANCODE_RCTRL;
	case 92: return SDL_SCANCODE_PAGEUP;
	case 93: return SDL_SCANCODE_PAGEDOWN;
	}
	return 0;
}

static Control button(int androidKey, const char *label, float x, float y, bool toggle = false)
{
	Control c;
	c.type = BUTTON;
	c.scancode = androidToScancode(androidKey);
	c.label = label;
	c.x = x; c.y = y;
	c.toggle = toggle;
	return c;
}

static Control dpad()
{
	Control c;
	c.type = DPAD;
	c.x = 0.13f; c.y = 0.68f;
	c.size = 150;
	return c;
}

static std::vector<Control> genericDefault()
{
	std::vector<Control> v;
	v.push_back(dpad());
	v.push_back(button(31, "C", 0.93f, 0.62f));
	v.push_back(button(52, "B", 0.85f, 0.76f));
	v.push_back(button(54, "A", 0.77f, 0.88f));
	v.push_back(button(29, "X", 0.85f, 0.48f));
	v.push_back(button(47, "Y", 0.93f, 0.36f));
	v.push_back(button(32, "Z", 0.77f, 0.62f));
	v.push_back(button(45, "L", 0.06f, 0.12f));
	v.push_back(button(51, "R", 0.94f, 0.12f));
	v.push_back(button(59, "SHIFT", 0.06f, 0.30f));
	v.push_back(button(113, "CTRL", 0.06f, 0.44f));
	v.push_back(button(57, "ALT", 0.14f, 0.30f));
	return v;
}

static std::vector<Control> oneshotDefault()
{
	std::vector<Control> v;
	v.push_back(dpad());
	v.push_back(button(31, "OK", 0.93f, 0.62f));
	v.push_back(button(52, "BACK", 0.85f, 0.76f));
	v.push_back(button(54, "RUN", 0.77f, 0.88f, true));
	v.push_back(button(29, "MENU", 0.85f, 0.48f));
	v.push_back(button(47, "ITEMS", 0.93f, 0.36f));
	v.push_back(button(32, "DESEL", 0.77f, 0.62f));
	v.push_back(button(51, "FAST", 0.94f, 0.12f));
	v.push_back(button(131, "KEYS", 0.06f, 0.12f));
	return v;
}

static bool loadLayout(const std::string &path, std::vector<Control> &out)
{
	std::ifstream f(path, std::ios::binary);
	if (!f)
		return false;
	std::stringstream ss;
	ss << f.rdbuf();

	try {
		json::value root = json::parse5(ss.str());
		if (!root.is_object())
			return false;
		auto &o = root.as_object();
		auto it = o.find("controls");
		if (it == o.end() || !it->second.is_array())
			return false;

		std::vector<Control> v;
		for (auto &cv : it->second.as_array()) {
			if (!cv.is_object())
				continue;
			auto &co = cv.as_object();
			Control c;
			auto get = [&](const char *k) -> const json::value * {
				auto i = co.find(k);
				return i == co.end() ? 0 : &i->second;
			};
			const json::value *p;
			if ((p = get("type")) && p->is_string())
				c.type = p->as_string() == "dpad" ? DPAD : BUTTON;
			if ((p = get("key")) && p->is_number())
				c.scancode = androidToScancode((int)p->as_number());
			if ((p = get("label")) && p->is_string())
				c.label = p->as_string();
			if ((p = get("x")) && p->is_number())
				c.x = (float)p->as_number();
			if ((p = get("y")) && p->is_number())
				c.y = (float)p->as_number();
			if ((p = get("size")) && p->is_number())
				c.size = (float)p->as_number();
			if ((p = get("opacity")) && p->is_number())
				c.opacity = (int)p->as_number();
			if ((p = get("toggle")) && p->is_boolean())
				c.toggle = p->as_boolean();
			if (c.type == BUTTON && c.scancode == 0)
				continue; /* "mouse" and unknown types */
			v.push_back(c);
		}
		if (v.empty())
			return false;
		out.swap(v);
		return true;
	} catch (...) {
		Debug() << "Touch layout" << path << "could not be read";
		return false;
	}
}

static bool hasTouchScreen()
{
#if defined(__IPHONEOS__) || defined(__ANDROID__)
	return true;
#else
	return SDL_GetNumTouchDevices() > 0;
#endif
}

void init(const std::string &gameDir, const std::string &layoutDir, bool oneshot)
{
	s.mtx = SDL_CreateMutex();

	const char *env = SDL_getenv("MKXPZ_TOUCH");
	if (env) {
		s.enabled = env[0] == '1' || env[0] == '2';
		s.sticky = env[0] == '2';
	}
	else
		s.enabled = hasTouchScreen();

	std::string id = gameDir;
	while (!id.empty() && (id.back() == '/' || id.back() == '\\'))
		id.pop_back();
	size_t slash = id.find_last_of("/\\");
	if (slash != std::string::npos)
		id = id.substr(slash + 1);

	if (!loadLayout(gameDir + "/mkxpz-touch.json", s.controls) &&
	    !loadLayout(layoutDir + "/" + id + ".json", s.controls))
		s.controls = oneshot ? oneshotDefault() : genericDefault();

	if (oneshot) {
		Control j;
		j.type = JOURNAL;
		j.label = "BOOK";
		j.x = 0.82f; j.y = 0.12f;
		j.size = 44;
		j.opacity = 70;
		s.controls.push_back(j);
	}

	Debug() << "Touch controls:" << (s.enabled ? "on" : "off (no touch screen; MKXPZ_TOUCH=1 forces them, 2 keeps them always visible)")
	        << s.controls.size() << "controls";
}

/* ------------------------------------------------------------- input */

static void drawableSize(SDL_Window *win, int &w, int &h)
{
	SDL_GL_GetDrawableSize(win, &w, &h);
	if (w <= 0 || h <= 0)
		SDL_GetWindowSize(win, &w, &h);
}

static float dpPx(int w, int h)
{
	/* Phones in landscape are ~360-420dp tall; scale from the short side. */
	return std::max(1.0f, std::min(w, h) / 380.0f);
}

static bool visibleLocked()
{
	return s.enabled && s.gameVisible && !s.autoHidden;
}

/* Which control is under (px, py)? -1 if none. */
static int hit(float px, float py, int w, int h, bool allowDpad)
{
	float dp = dpPx(w, h);
	int best = -1;
	float bestD = 1e9f;
	for (size_t i = 0; i < s.controls.size(); i++) {
		const Control &c = s.controls[i];
		if (c.type == JOURNAL && !s.journalAvailable)
			continue;
		if (c.type == DPAD && !allowDpad)
			continue;
		float cx = c.x * w, cy = c.y * h;
		float r = c.size * dp / 2 * (c.type == DPAD ? 1.25f : 1.1f);
		float d = std::hypot(px - cx, py - cy);
		if (d <= r && d < bestD) {
			best = (int)i;
			bestD = d;
		}
	}
	return best;
}

static int dpadDir(const Control &c, float px, float py, int w, int h)
{
	float dx = px - c.x * w, dy = py - c.y * h;
	float dead = c.size * dpPx(w, h) * 0.12f;
	if (std::hypot(dx, dy) < dead)
		return 0;
	float a = std::atan2(-dy, dx) * 180.0f / (float)M_PI; /* 0 = right, 90 = up */
	if (a < 0) a += 360;
	int sector = (int)((a + 22.5f) / 45.0f) % 8;
	static const int dirs[8] = { 8, 8 | 1, 1, 1 | 4, 4, 4 | 2, 2, 2 | 8 };
	return dirs[sector];
}

static void recompute(uint8_t *keyStates, int w, int h)
{
	bool now[SDL_NUM_SCANCODES] = {};

	for (Control &c : s.controls)
		if (c.type == DPAD)
			c.dir = 0;

	for (auto &fc : s.fingerCtl) {
		if (fc.second < 0)
			continue;
		Control &c = s.controls[fc.second];
		if (c.type == DPAD) {
			/* direction is stored per finger in recomputeDpad */
		} else if (c.type == BUTTON && !c.toggle) {
			now[c.scancode] = true;
		}
	}

	for (Control &c : s.controls)
		if (c.type == BUTTON && c.toggle && c.latched)
			now[c.scancode] = true;

	/* dpad directions */
	for (auto &fc : s.fingerCtl) {
		if (fc.second < 0)
			continue;
		Control &c = s.controls[fc.second];
		if (c.type != DPAD)
			continue;
		auto &p = s.fingerPos[fc.first];
		c.dir |= dpadDir(c, p.first * w, p.second * h, w, h);
	}
	for (Control &c : s.controls) {
		if (c.type != DPAD)
			continue;
		if (c.dir & 1) now[SDL_SCANCODE_UP] = true;
		if (c.dir & 2) now[SDL_SCANCODE_DOWN] = true;
		if (c.dir & 4) now[SDL_SCANCODE_LEFT] = true;
		if (c.dir & 8) now[SDL_SCANCODE_RIGHT] = true;
	}

	for (int i = 1; i < SDL_NUM_SCANCODES; i++) {
		if (now[i] != s.held[i]) {
			s.held[i] = now[i];
			keyStates[i] = now[i];
			s.dirty = true;
		}
	}
}

static void releaseAll(uint8_t *keyStates)
{
	s.fingerCtl.clear();
	s.fingerPos.clear();
	for (Control &c : s.controls)
		c.latched = false;
	recompute(keyStates, 1, 1);
}

bool handleEvent(const SDL_Event &e, SDL_Window *win, uint8_t *keyStates)
{
	if (!s.mtx)
		return false;

	SDL_LockMutex(s.mtx);
	bool used = false;

	switch (e.type) {
	case SDL_KEYDOWN:
	case SDL_CONTROLLERBUTTONDOWN:
		/* A keyboard or a gamepad is being used: get out of the way. */
		if (s.enabled && !s.autoHidden && !s.sticky) {
			s.autoHidden = true;
			releaseAll(keyStates);
			s.dirty = true;
		}
		break;

	case SDL_FINGERDOWN:
	case SDL_FINGERMOTION:
	case SDL_FINGERUP: {
		if (!s.enabled)
			break;
		if (s.autoHidden) {
			s.autoHidden = false;
			s.dirty = true;
		}
		int w, h;
		drawableSize(win, w, h);
		float px = e.tfinger.x * w, py = e.tfinger.y * h;
		SDL_FingerID id = e.tfinger.fingerId;

		if (s.journalOpen) {
			/* The journal covers the game; any tap closes it. */
			if (e.type == SDL_FINGERDOWN) {
				s.journalOpen = false;
				s.dirty = true;
			}
			used = true;
			break;
		}

		if (!visibleLocked())
			break;

		if (e.type == SDL_FINGERDOWN) {
			int c = hit(px, py, w, h, true);
			s.fingerCtl[id] = c;
			s.fingerPos[id] = std::make_pair(e.tfinger.x, e.tfinger.y);
			if (c >= 0) {
				Control &ctl = s.controls[c];
				if (ctl.type == BUTTON && ctl.toggle)
					ctl.latched = !ctl.latched;
				if (ctl.type == JOURNAL) {
					s.journalOpen = true;
					s.fingerCtl[id] = -1;
				}
				used = true;
				s.dirty = true;
			}
		} else if (e.type == SDL_FINGERMOTION) {
			auto it = s.fingerCtl.find(id);
			if (it == s.fingerCtl.end())
				break;
			s.fingerPos[id] = std::make_pair(e.tfinger.x, e.tfinger.y);
			if (it->second >= 0) {
				used = true;
				Control &cur = s.controls[it->second];
				/* slide from one button to the next (not out of the dpad) */
				if (cur.type == BUTTON && !cur.toggle) {
					int c = hit(px, py, w, h, false);
					if (c >= 0 && c != it->second && s.controls[c].type == BUTTON && !s.controls[c].toggle)
						it->second = c;
				}
			}
		} else {
			auto it = s.fingerCtl.find(id);
			if (it != s.fingerCtl.end()) {
				used = it->second >= 0;
				s.fingerCtl.erase(it);
			}
			s.fingerPos.erase(id);
		}
		recompute(keyStates, w, h);
		break;
	}

	case SDL_WINDOWEVENT:
		if (e.window.event == SDL_WINDOWEVENT_FOCUS_LOST)
			releaseAll(keyStates);
		s.dirty = true;
		break;
	}

	SDL_UnlockMutex(s.mtx);
	return used;
}

void setGameWantsVisible(bool visible)
{
	if (!s.mtx)
		return;
	SDL_LockMutex(s.mtx);
	if (s.gameVisible != visible) {
		s.gameVisible = visible;
		s.dirty = true;
	}
	SDL_UnlockMutex(s.mtx);
}

static bool isFile(const std::string &p)
{
	SDL_RWops *f = SDL_RWFromFile(p.c_str(), "rb");
	if (!f)
		return false;
	SDL_RWclose(f);
	return true;
}

void setJournal(const std::string &gameDir, const std::string &lang, const std::string &page)
{
	if (!s.mtx)
		return;
	std::string found;
	if (!page.empty()) {
		std::string l = lang;
		std::transform(l.begin(), l.end(), l.begin(), ::tolower);
		std::vector<std::string> dirs;
		if (!l.empty()) {
			dirs.push_back(l + "/");
			dirs.push_back(l.substr(0, l.find('_')) + "/");
		}
		dirs.push_back("");
		for (auto &d : dirs) {
			for (const char *ext : { ".png", ".bmp" }) {
				std::string p = gameDir + "/Graphics/Journal/" + d + page + ext;
				if (isFile(p)) { found = p; break; }
			}
			if (!found.empty()) break;
		}
	}
	SDL_LockMutex(s.mtx);
	s.journalPath = found;
	s.dirty = true;
	SDL_UnlockMutex(s.mtx);
}

void setJournalAvailable(bool available)
{
	if (!s.mtx)
		return;
	SDL_LockMutex(s.mtx);
	if (available != s.journalAvailable) {
		s.journalAvailable = available;
		s.dirty = true;
	}
	SDL_UnlockMutex(s.mtx);
}

bool journalOpen()
{
	return s.journalOpen;
}

/* ------------------------------------------------------------ raster */

struct Canvas
{
	std::vector<uint32_t> px; /* RGBA in memory order (R first) */
	int w, h;

	Canvas(int w, int h) : px((size_t)w * h, 0), w(w), h(h) {}

	/* source-over blend of a straight-alpha colour */
	inline void blend(int x, int y, float r, float g, float b, float a)
	{
		if (x < 0 || y < 0 || x >= w || y >= h || a <= 0)
			return;
		uint8_t *d = reinterpret_cast<uint8_t *>(&px[(size_t)y * w + x]);
		float da = d[3] / 255.0f;
		float oa = a + da * (1 - a);
		if (oa <= 0)
			return;
		d[0] = (uint8_t)((r * a + d[0] / 255.0f * da * (1 - a)) / oa * 255);
		d[1] = (uint8_t)((g * a + d[1] / 255.0f * da * (1 - a)) / oa * 255);
		d[2] = (uint8_t)((b * a + d[2] / 255.0f * da * (1 - a)) / oa * 255);
		d[3] = (uint8_t)(oa * 255);
	}

	void disc(float cx, float cy, float r, float cr, float cg, float cb, float a, float ring = 0)
	{
		int x0 = (int)(cx - r - 1), x1 = (int)(cx + r + 1);
		int y0 = (int)(cy - r - 1), y1 = (int)(cy + r + 1);
		for (int y = y0; y <= y1; y++)
			for (int x = x0; x <= x1; x++) {
				float d = std::hypot(x + 0.5f - cx, y + 0.5f - cy);
				float cov = std::min(1.0f, std::max(0.0f, r - d + 0.5f));
				if (ring > 0)
					cov *= std::min(1.0f, std::max(0.0f, d - (r - ring) + 0.5f));
				if (cov > 0)
					blend(x, y, cr, cg, cb, a * cov);
			}
	}

	void triangle(float ax, float ay, float bx, float by, float cx, float cy, float a)
	{
		int x0 = (int)std::min({ ax, bx, cx }), x1 = (int)std::max({ ax, bx, cx }) + 1;
		int y0 = (int)std::min({ ay, by, cy }), y1 = (int)std::max({ ay, by, cy }) + 1;
		auto edge = [](float x0, float y0, float x1, float y1, float x, float y) {
			return (x1 - x0) * (y - y0) - (y1 - y0) * (x - x0);
		};
		float area = edge(ax, ay, bx, by, cx, cy);
		for (int y = y0; y <= y1; y++)
			for (int x = x0; x <= x1; x++) {
				float px = x + 0.5f, py = y + 0.5f;
				float w0 = edge(bx, by, cx, cy, px, py) / area;
				float w1 = edge(cx, cy, ax, ay, px, py) / area;
				float w2 = edge(ax, ay, bx, by, px, py) / area;
				if (w0 >= 0 && w1 >= 0 && w2 >= 0)
					blend(x, y, 1, 1, 1, a);
			}
	}

	void surface(SDL_Surface *src, int dx, int dy, int dw, int dh, float alpha, bool keyGreen)
	{
		SDL_Surface *conv = SDL_ConvertSurfaceFormat(src, SDL_PIXELFORMAT_ABGR8888, 0);
		if (!conv)
			return;
		SDL_LockSurface(conv);
		for (int y = 0; y < dh; y++) {
			int sy = y * conv->h / std::max(1, dh);
			const uint8_t *row = static_cast<const uint8_t *>(conv->pixels) + (size_t)sy * conv->pitch;
			for (int x = 0; x < dw; x++) {
				int sx = x * conv->w / std::max(1, dw);
				const uint8_t *p = row + sx * 4;
				if (keyGreen && p[0] == 0 && p[1] == 255 && p[2] == 0)
					continue;
				blend(dx + x, dy + y, p[0] / 255.0f, p[1] / 255.0f, p[2] / 255.0f, p[3] / 255.0f * alpha);
			}
		}
		SDL_UnlockSurface(conv);
		SDL_FreeSurface(conv);
	}
};

static void ensureFont(int px)
{
	if (s.font && s.fontPx == px)
		return;
	if (s.font)
		TTF_CloseFont(s.font);
	if (!TTF_WasInit())
		TTF_Init();
	SDL_RWops *rw = SDL_RWFromConstMem(assets_liberation_ttf, assets_liberation_ttf_len);
	s.font = TTF_OpenFontRW(rw, 1, px);
	s.fontPx = px;
	if (s.font)
		TTF_SetFontStyle(s.font, TTF_STYLE_BOLD);
}

static void label(Canvas &cv, const std::string &text, float cx, float cy, float maxW, float alpha)
{
	if (text.empty() || !s.font)
		return;
	SDL_Color white = { 255, 255, 255, 255 };
	SDL_Surface *t = TTF_RenderUTF8_Blended(s.font, text.c_str(), white);
	if (!t)
		return;
	int w = t->w, h = t->h;
	if (w > maxW) {
		h = (int)(h * maxW / w);
		w = (int)maxW;
	}
	cv.surface(t, (int)(cx - w / 2.0f), (int)(cy - h / 2.0f), w, h, alpha, false);
	SDL_FreeSurface(t);
}

static void rasterise(Canvas &cv)
{
	if (s.journalOpen) {
		/* dim the game, page centred */
		for (auto &p : cv.px)
			p = 0;
		for (int y = 0; y < cv.h; y++)
			for (int x = 0; x < cv.w; x++)
				cv.blend(x, y, 0, 0, 0, 0.75f);
		if (s.journalImg) {
			float k = std::min(cv.w * 0.9f / s.journalImg->w, cv.h * 0.9f / s.journalImg->h);
			int dw = (int)(s.journalImg->w * k), dh = (int)(s.journalImg->h * k);
			cv.surface(s.journalImg, (cv.w - dw) / 2, (cv.h - dh) / 2, dw, dh, 1, true);
		}
		return;
	}

	if (!visibleLocked())
		return;

	float dp = dpPx(cv.w, cv.h);
	ensureFont(std::max(8, (int)(15 * dp)));

	for (const Control &c : s.controls) {
		if (c.type == JOURNAL && !s.journalAvailable)
			continue;
		float cx = c.x * cv.w, cy = c.y * cv.h, r = c.size * dp / 2;
		float op = std::max(0, std::min(100, c.opacity)) / 100.0f;

		if (c.type == DPAD) {
			cv.disc(cx, cy, r, 0, 0, 0, 0.28f * op);
			cv.disc(cx, cy, r, 1, 1, 1, 0.45f * op, 2 * dp);
			float a = r * 0.62f, t = r * 0.2f;
			struct { int bit; float dx, dy; } arr[4] = { { 1, 0, -1 }, { 2, 0, 1 }, { 4, -1, 0 }, { 8, 1, 0 } };
			for (auto &ar : arr) {
				float on = (c.dir & ar.bit) ? 0.95f : 0.55f;
				float tx = cx + ar.dx * a, ty = cy + ar.dy * a;     /* tip */
				float bx = cx + ar.dx * (a - 1.6f * t), by = cy + ar.dy * (a - 1.6f * t);
				float px = -ar.dy * t, py = ar.dx * t;              /* perpendicular */
				cv.triangle(tx, ty, bx + px, by + py, bx - px, by - py, on * op);
			}
			continue;
		}

		bool down = c.type == BUTTON && (s.held[c.scancode] || (c.toggle && c.latched));
		cv.disc(cx, cy, r, down ? 1.0f : 0, down ? 1.0f : 0, down ? 1.0f : 0, (down ? 0.45f : 0.3f) * op);
		cv.disc(cx, cy, r, 1, 1, 1, 0.55f * op, 2 * dp);
		label(cv, c.label, cx, cy, r * 1.6f, 0.9f * op);
	}
}

void draw(int w, int h)
{
	if (!s.mtx || w <= 0 || h <= 0)
		return;

	SDL_LockMutex(s.mtx);
	bool show = s.journalOpen || visibleLocked();
	if (!show && !s.haveTex) {
		SDL_UnlockMutex(s.mtx);
		return;
	}

	if (s.journalImgPath != s.journalPath) {
		if (s.journalImg)
			SDL_FreeSurface(s.journalImg);
		s.journalImg = s.journalPath.empty() ? 0 : IMG_Load(s.journalPath.c_str());
		s.journalImgPath = s.journalPath;
		s.dirty = true;
	}

	if (w != s.texW || h != s.texH)
		s.dirty = true;

	if (s.dirty || !s.haveTex) {
		s.texW = w;
		s.texH = h;
		Canvas cv(w, h);
		rasterise(cv);
		if (!s.haveTex) {
			s.tex = TEX::gen();
			s.haveTex = true;
		}
		TEX::bind(s.tex);
		TEX::setRepeat(false);
		TEX::setSmooth(false);
		TEX::uploadImage(w, h, cv.px.data(), GL_RGBA);
		s.dirty = false;
	}
	SDL_UnlockMutex(s.mtx);

	if (!show)
		return;

	FBO::unbind();
	glState.viewport.pushSet(IntRect(0, 0, w, h));
	glState.blend.pushSet(true);
	glState.blendMode.pushSet(BlendNormal);

	SimpleShader &shader = shState->shaders().simple;
	shader.bind();
	shader.applyViewportProj();
	shader.setTranslation(Vec2i());
	shader.setTexSize(Vec2i(w, h));
	TEX::bind(s.tex);

	/* The default framebuffer is bottom-up: flip. */
	Quad &quad = shState->gpQuad();
	quad.setTexPosRect(FloatRect(0, 0, w, h), FloatRect(0, h, w, -h));
	quad.draw();

	glState.blendMode.pop();
	glState.blend.pop();
	glState.viewport.pop();
}

void shutdownGL()
{
	if (s.haveTex) {
		TEX::del(s.tex);
		s.haveTex = false;
	}
}

}
