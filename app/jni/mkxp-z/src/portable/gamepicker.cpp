/*
 * gamepicker.cpp
 *
 * The game list shown when the engine is started without a game
 * (iOS / iPadOS home screen icon, Linux phone app launcher). Touch,
 * mouse, keyboard and gamepad. Drawn with SDL_Renderer before the GL
 * window exists.
 */

#include "platform.h"
#include "exeicon.h"

#include <SDL.h>
#include <SDL_image.h>
#include <SDL_ttf.h>

#include <algorithm>
#include <cmath>
#include <dirent.h>
#include <string>
#include <sys/stat.h>
#include <vector>

extern unsigned char assets_liberation_ttf[];
extern unsigned int assets_liberation_ttf_len;

namespace Portable
{

struct Entry
{
	std::string dir, title, sub;
	SDL_Texture *icon = 0;
};

static void scanInto(const std::string &root, std::vector<Entry> &out, int depth)
{
	DIR *d = opendir(root.c_str());
	if (!d)
		return;
	std::vector<std::string> names;
	while (dirent *e = readdir(d)) {
		if (e->d_name[0] == '.')
			continue;
		names.push_back(e->d_name);
	}
	closedir(d);
	std::sort(names.begin(), names.end());
	for (auto &n : names) {
		std::string p = root + "/" + n;
		struct stat st;
		if (stat(p.c_str(), &st) != 0 || !S_ISDIR(st.st_mode))
			continue;
		if (isGameDir(p)) {
			bool dup = false;
			for (auto &x : out)
				dup |= x.dir == p;
			if (!dup) {
				Entry en;
				en.dir = p;
				en.title = gameTitle(p);
				en.sub = n;
				out.push_back(en);
			}
		} else if (depth > 0) {
			scanInto(p, out, depth - 1);
		}
	}
}

static std::vector<Entry> scan()
{
	std::vector<Entry> v;
	for (auto &r : gameRoots())
		scanInto(r, v, 1);
	std::stable_sort(v.begin(), v.end(), [](const Entry &a, const Entry &b) {
		return SDL_strcasecmp(a.title.c_str(), b.title.c_str()) < 0;
	});
	return v;
}

static SDL_Texture *text(SDL_Renderer *r, TTF_Font *f, const std::string &s, SDL_Color c, int &w, int &h)
{
	w = h = 0;
	if (s.empty() || !f)
		return 0;
	SDL_Surface *sf = TTF_RenderUTF8_Blended(f, s.c_str(), c);
	if (!sf)
		return 0;
	SDL_Texture *t = SDL_CreateTextureFromSurface(r, sf);
	w = sf->w;
	h = sf->h;
	SDL_FreeSurface(sf);
	return t;
}

static void drawText(SDL_Renderer *r, TTF_Font *f, const std::string &s, SDL_Color c, int x, int y, int maxW, bool centre = false)
{
	int w, h;
	SDL_Texture *t = text(r, f, s, c, w, h);
	if (!t)
		return;
	SDL_Rect src = { 0, 0, std::min(w, maxW), h };
	SDL_Rect dst = { centre ? x - src.w / 2 : x, y - h / 2, src.w, h };
	SDL_RenderCopy(r, t, &src, &dst);
	SDL_DestroyTexture(t);
}

static void fillRound(SDL_Renderer *r, SDL_Rect rc, int rad)
{
	SDL_Rect mid = { rc.x, rc.y + rad, rc.w, rc.h - 2 * rad };
	SDL_RenderFillRect(r, &mid);
	for (int dy = 0; dy < rad; dy++) {
		int inset = rad - (int)std::sqrt((double)(rad * rad - (rad - dy) * (rad - dy)));
		SDL_Rect top = { rc.x + inset, rc.y + dy, rc.w - 2 * inset, 1 };
		SDL_Rect bot = { rc.x + inset, rc.y + rc.h - 1 - dy, rc.w - 2 * inset, 1 };
		SDL_RenderFillRect(r, &top);
		SDL_RenderFillRect(r, &bot);
	}
}

static void loadIcon(SDL_Renderer *r, Entry &e)
{
	for (const char *n : { "icon.png", "Icon.png", "Graphics/Icons/icon.png" }) {
		SDL_Surface *s = IMG_Load((e.dir + "/" + n).c_str());
		if (s) {
			e.icon = SDL_CreateTextureFromSurface(r, s);
			SDL_FreeSurface(s);
			return;
		}
	}
	std::string cacheDir = userDir() + "/icons";
	std::string cached = cacheDir + "/" + e.sub + ".png";
	SDL_Surface *s = IMG_Load(cached.c_str());
	if (!s) {
		/* first time: from the .exe, then cached */
		s = gameExeIcon(e.dir, e.title);
		if (s) {
			mkdir(cacheDir.c_str(), 0755);
			IMG_SavePNG(s, cached.c_str());
		}
	}
	if (s) {
		e.icon = SDL_CreateTextureFromSurface(r, s);
		SDL_FreeSurface(s);
	}
}

std::string runGamePicker()
{
	if (TTF_Init() < 0)
		return "";
	IMG_Init(IMG_INIT_PNG);

	Uint32 flags = SDL_WINDOW_RESIZABLE | SDL_WINDOW_ALLOW_HIGHDPI;
#if defined(__IPHONEOS__)
	flags |= SDL_WINDOW_FULLSCREEN | SDL_WINDOW_BORDERLESS;
#endif
	SDL_Window *win = SDL_CreateWindow("mkxp-z", SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED, 900, 560, flags);
	if (!win) {
		TTF_Quit();
		return "";
	}
	SDL_Renderer *r = SDL_CreateRenderer(win, -1, SDL_RENDERER_ACCELERATED | SDL_RENDERER_PRESENTVSYNC);
	if (!r)
		r = SDL_CreateRenderer(win, -1, SDL_RENDERER_SOFTWARE);
	if (!r) {
		SDL_DestroyWindow(win);
		TTF_Quit();
		return "";
	}
	SDL_SetRenderDrawBlendMode(r, SDL_BLENDMODE_BLEND);

	std::vector<SDL_GameController *> pads;
	for (int i = 0; i < SDL_NumJoysticks(); i++)
		if (SDL_IsGameController(i))
			pads.push_back(SDL_GameControllerOpen(i));

	std::vector<Entry> games = scan();
	for (auto &g : games)
		loadIcon(r, g);

	TTF_Font *big = 0, *small = 0;
	int fontScale = 0;

	int sel = 0;
	float scroll = 0, vel = 0;
	bool dragging = false, moved = false;
	float downY = 0, lastY = 0;
	Uint32 lastRescan = SDL_GetTicks();
	std::string chosen;
	bool quit = false;

	while (!quit && chosen.empty()) {
		int W, H;
		SDL_GetRendererOutputSize(r, &W, &H);
		int ww, wh;
		SDL_GetWindowSize(win, &ww, &wh);
		float pxPerPt = ww > 0 ? (float)W / ww : 1;
		float dp = std::max(1.0f, std::min(W, H) / 380.0f);
		int rowH = (int)(64 * dp), top = (int)(56 * dp), pad = (int)(12 * dp);

		if (fontScale != (int)(dp * 4)) {
			fontScale = (int)(dp * 4);
			if (big) TTF_CloseFont(big);
			if (small) TTF_CloseFont(small);
			big = TTF_OpenFontRW(SDL_RWFromConstMem(assets_liberation_ttf, assets_liberation_ttf_len), 1, (int)(20 * dp));
			small = TTF_OpenFontRW(SDL_RWFromConstMem(assets_liberation_ttf, assets_liberation_ttf_len), 1, (int)(13 * dp));
		}

		float maxScroll = std::max(0.0f, (float)games.size() * rowH - (H - top - pad));

		SDL_Event e;
		while (SDL_PollEvent(&e)) {
			switch (e.type) {
			case SDL_QUIT:
				quit = true;
				break;
			case SDL_KEYDOWN:
				switch (e.key.keysym.sym) {
				case SDLK_UP: sel = std::max(0, sel - 1); break;
				case SDLK_DOWN: sel = std::min((int)games.size() - 1, sel + 1); break;
				case SDLK_RETURN: case SDLK_SPACE: case SDLK_z: case SDLK_c:
					if (sel >= 0 && sel < (int)games.size()) chosen = games[sel].dir;
					break;
				case SDLK_ESCAPE: case SDLK_AC_BACK: quit = true; break;
				}
				break;
			case SDL_CONTROLLERDEVICEADDED:
				pads.push_back(SDL_GameControllerOpen(e.cdevice.which));
				break;
			case SDL_CONTROLLERBUTTONDOWN:
				switch (e.cbutton.button) {
				case SDL_CONTROLLER_BUTTON_DPAD_UP: sel = std::max(0, sel - 1); break;
				case SDL_CONTROLLER_BUTTON_DPAD_DOWN: sel = std::min((int)games.size() - 1, sel + 1); break;
				case SDL_CONTROLLER_BUTTON_A: case SDL_CONTROLLER_BUTTON_START:
					if (sel >= 0 && sel < (int)games.size()) chosen = games[sel].dir;
					break;
				}
				break;
			case SDL_MOUSEWHEEL:
				scroll -= e.wheel.y * rowH;
				break;
			case SDL_MOUSEBUTTONDOWN:
			case SDL_FINGERDOWN: {
				float y = e.type == SDL_FINGERDOWN ? e.tfinger.y * H : e.button.y * pxPerPt;
				if (e.type == SDL_MOUSEBUTTONDOWN && e.button.which == SDL_TOUCH_MOUSEID)
					break;
				dragging = true;
				moved = false;
				downY = lastY = y;
				vel = 0;
				break;
			}
			case SDL_MOUSEMOTION:
			case SDL_FINGERMOTION: {
				if (!dragging)
					break;
				if (e.type == SDL_MOUSEMOTION && e.motion.which == SDL_TOUCH_MOUSEID)
					break;
				float y = e.type == SDL_FINGERMOTION ? e.tfinger.y * H : e.motion.y * pxPerPt;
				if (std::fabs(y - downY) > 8 * dp)
					moved = true;
				if (moved) {
					vel = lastY - y;
					scroll += vel;
				}
				lastY = y;
				break;
			}
			case SDL_MOUSEBUTTONUP:
			case SDL_FINGERUP: {
				if (e.type == SDL_MOUSEBUTTONUP && e.button.which == SDL_TOUCH_MOUSEID)
					break;
				if (!dragging)
					break;
				dragging = false;
				if (!moved) {
					float y = e.type == SDL_FINGERUP ? e.tfinger.y * H : e.button.y * pxPerPt;
					int i = (int)((y - top + scroll) / rowH);
					if (y > top && i >= 0 && i < (int)games.size()) {
						sel = i;
						chosen = games[i].dir;
					}
				}
				break;
			}
			}
		}

		/* keep the selection on screen */
		if (!dragging) {
			scroll += vel;
			vel *= 0.92f;
			if (std::fabs(vel) < 0.5f)
				vel = 0;
		}
		if (sel >= 0 && !dragging && vel == 0) {
			float yTop = (float)sel * rowH, yBot = yTop + rowH;
			if (yTop < scroll) scroll = yTop;
			if (yBot > scroll + (H - top - pad)) scroll = yBot - (H - top - pad);
		}
		scroll = std::max(0.0f, std::min(maxScroll, scroll));

		/* new games copied in (Files app, file manager): rescan */
		if (SDL_GetTicks() - lastRescan > 2500) {
			lastRescan = SDL_GetTicks();
			std::vector<Entry> now = scan();
			bool same = now.size() == games.size();
			for (size_t i = 0; same && i < now.size(); i++)
				same = now[i].dir == games[i].dir;
			if (!same) {
				for (auto &g : games)
					if (g.icon) SDL_DestroyTexture(g.icon);
				games.swap(now);
				for (auto &g : games)
					loadIcon(r, g);
				sel = std::min(sel, (int)games.size() - 1);
			}
		}

		/* ---- draw */
		SDL_SetRenderDrawColor(r, 18, 18, 24, 255);
		SDL_RenderClear(r);

		SDL_Color white = { 240, 240, 245, 255 }, grey = { 150, 150, 165, 255 }, accent = { 255, 200, 90, 255 };
		drawText(r, big, "mkxp-z", accent, pad, top / 2, W);

		if (games.empty()) {
			std::vector<std::string> roots = gameRoots();
			int y = H / 2 - (int)(40 * dp);
			drawText(r, big, "No games found", white, W / 2, y, W - 2 * pad, true);
			y += (int)(34 * dp);
			drawText(r, small, "Copy a game folder (the one with Game.ini / Game.exe) into:", grey, W / 2, y, W - 2 * pad, true);
			y += (int)(24 * dp);
			drawText(r, small, roots.empty() ? "" : roots.front(), white, W / 2, y, W - 2 * pad, true);
#if defined(__IPHONEOS__)
			y += (int)(24 * dp);
			drawText(r, small, "Files app > On My iPhone/iPad > mkxp-z", grey, W / 2, y, W - 2 * pad, true);
#endif
		} else {
			SDL_Rect clip = { 0, top, W, H - top };
			SDL_RenderSetClipRect(r, &clip);
			for (size_t i = 0; i < games.size(); i++) {
				int y = top + (int)(i * rowH - scroll);
				if (y + rowH < top || y > H)
					continue;
				SDL_Rect row = { pad, y + (int)(3 * dp), W - 2 * pad, rowH - (int)(6 * dp) };
				if ((int)i == sel)
					SDL_SetRenderDrawColor(r, 60, 60, 80, 255);
				else
					SDL_SetRenderDrawColor(r, 32, 32, 42, 255);
				fillRound(r, row, (int)(10 * dp));

				int is = row.h - (int)(12 * dp);
				SDL_Rect ic = { row.x + (int)(8 * dp), row.y + (row.h - is) / 2, is, is };
				if (games[i].icon) {
					SDL_RenderCopy(r, games[i].icon, 0, &ic);
				} else {
					SDL_SetRenderDrawColor(r, 90, 70, 140, 255);
					fillRound(r, ic, (int)(8 * dp));
					std::string initial = games[i].title.substr(0, 1);
					drawText(r, big, initial, white, ic.x + ic.w / 2, ic.y + ic.h / 2, ic.w, true);
				}
				int tx = ic.x + ic.w + (int)(12 * dp);
				drawText(r, big, games[i].title, white, tx, row.y + row.h / 2 - (int)(9 * dp), row.w - (tx - row.x) - pad);
				drawText(r, small, games[i].sub, grey, tx, row.y + row.h / 2 + (int)(13 * dp), row.w - (tx - row.x) - pad);
			}
			SDL_RenderSetClipRect(r, 0);
		}

		SDL_RenderPresent(r);
		if (games.empty())
			SDL_Delay(30);
	}

	for (auto &g : games)
		if (g.icon) SDL_DestroyTexture(g.icon);
	for (auto *p : pads)
		if (p) SDL_GameControllerClose(p);
	if (big) TTF_CloseFont(big);
	if (small) TTF_CloseFont(small);
	SDL_DestroyRenderer(r);
	SDL_DestroyWindow(win);
	TTF_Quit();

	return chosen;
}

}
