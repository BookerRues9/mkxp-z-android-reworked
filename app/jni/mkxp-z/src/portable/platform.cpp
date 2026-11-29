/*
 * platform.cpp
 *
 * See platform.h.
 */

#include "platform.h"
#include "touchoverlay.h"

#include "config.h"
#include "util/debugwriter.h"

#include <SDL.h>

#include <algorithm>
#include <cctype>
#include <cstdlib>
#include <cstring>
#include <fstream>
#include <mutex>
#include <dirent.h>
#include <sys/stat.h>
#include <unistd.h>

#if !defined(_WIN32)
#include <pwd.h>
#endif

namespace Portable
{

/* ------------------------------------------------------------ files */

static bool isDir(const std::string &p)
{
	struct stat st;
	return stat(p.c_str(), &st) == 0 && S_ISDIR(st.st_mode);
}

static bool isFile(const std::string &p)
{
	struct stat st;
	return stat(p.c_str(), &st) == 0 && S_ISREG(st.st_mode);
}

static void mkdirs(const std::string &p)
{
	std::string cur;
	for (size_t i = 0; i < p.size(); i++) {
		cur += p[i];
		if ((p[i] == '/' && i > 0) || i + 1 == p.size())
			mkdir(cur.c_str(), 0755);
	}
}

static std::string home()
{
	const char *h = getenv("HOME");
	if (h && *h)
		return h;
#if !defined(_WIN32)
	struct passwd *pw = getpwuid(getuid());
	if (pw && pw->pw_dir)
		return pw->pw_dir;
#endif
	return ".";
}

static std::string env(const char *name, const std::string &def = "")
{
	const char *v = getenv(name);
	return (v && *v) ? std::string(v) : def;
}

static std::string xdgData()
{
	return env("XDG_DATA_HOME", home() + "/.local/share");
}

/* Confined Linux apps (Ubuntu Touch clicks, flatpak) only see a folder
 * named after the app. */
static std::string confinedName()
{
	std::string appId = env("APP_ID");           /* Ubuntu Touch: pkg_app_version */
	if (!appId.empty())
		return appId.substr(0, appId.find('_'));
	return env("FLATPAK_ID");
}

/* ~/Documents or the localised XDG documents folder */
static std::string documentsDir()
{
#if defined(__IPHONEOS__)
	return home() + "/Documents";
#else
	std::string d = env("XDG_DOCUMENTS_DIR");
	if (d.empty()) {
		std::ifstream f(env("XDG_CONFIG_HOME", home() + "/.config") + "/user-dirs.dirs");
		std::string line;
		while (std::getline(f, line)) {
			if (line.compare(0, 18, "XDG_DOCUMENTS_DIR=") != 0)
				continue;
			d = line.substr(18);
			d.erase(std::remove(d.begin(), d.end(), '"'), d.end());
			if (d.compare(0, 5, "$HOME") == 0)
				d = home() + d.substr(5);
		}
	}
	if (d.empty())
		d = home() + "/Documents";
	if (!confinedName().empty() && access(d.c_str(), W_OK) != 0)
		d = userDir() + "/Documents";
	return d;
#endif
}

std::vector<std::string> gameRoots()
{
	std::vector<std::string> r;
	std::string e = env("MKXPZ_GAMES");
	size_t start = 0;
	while (!e.empty() && start <= e.size()) {
		size_t c = e.find(':', start);
		std::string part = e.substr(start, c == std::string::npos ? std::string::npos : c - start);
		if (!part.empty())
			r.push_back(part);
		if (c == std::string::npos)
			break;
		start = c + 1;
	}
#if defined(__IPHONEOS__)
	/* Visible in the Files app ("On My iPhone > mkxp-z"). */
	r.push_back(home() + "/Documents");
#else
	std::string conf = confinedName();
	if (!conf.empty())
		r.push_back(xdgData() + "/" + conf + "/games");
	r.push_back(xdgData() + "/mkxp-z/games");
	r.push_back(home() + "/Games/RPG Maker");
	r.push_back(home() + "/Games");
#endif
	return r;
}

std::string dataDir()
{
	std::vector<std::string> c;
	std::string e = env("MKXPZ_DATA");
	if (!e.empty())
		c.push_back(e);
	char *base = SDL_GetBasePath();
	if (base) {
		std::string b = base;
		SDL_free(base);
		c.push_back(b + "mkxpz-data");             /* iOS app bundle */
		c.push_back(b + "mkxp-z");                 /* portable folder */
		c.push_back(b + "../share/mkxp-z");        /* bin/../share */
		c.push_back(b + "share/mkxp-z");
	}
	c.push_back("/usr/share/mkxp-z");
	for (auto &d : c)
		if (isDir(d + "/oneshot") || isDir(d + "/patches"))
			return d;
	return c.empty() ? "." : c.front();
}

std::string userDir()
{
#if defined(__IPHONEOS__)
	std::string d = home() + "/Library/Application Support/mkxp-z";
#else
	std::string conf = confinedName();
	std::string d = xdgData() + "/" + (conf.empty() ? std::string("mkxp-z") : conf);
#endif
	mkdirs(d);
	return d;
}

/* ------------------------------------------------------------ games */

bool isGameDir(const std::string &dir)
{
	static const char *marks[] = {
		"Game.ini", "game.ini", "mkxp.json", "Game.rgssad", "Game.rgss2a", "Game.rgss3a",
		"Data/Scripts.rxdata", "Data/xScripts.rxdata", "Data/Scripts.rvdata", "Data/Scripts.rvdata2",
	};
	for (const char *m : marks)
		if (isFile(dir + "/" + m))
			return true;
	return false;
}

static bool validUtf8(const std::string &s)
{
	size_t i = 0;
	while (i < s.size()) {
		unsigned char c = s[i];
		int n = c < 0x80 ? 0 : (c >> 5) == 6 ? 1 : (c >> 4) == 14 ? 2 : (c >> 3) == 30 ? 3 : -1;
		if (n < 0)
			return false;
		for (int k = 1; k <= n; k++)
			if (i + k >= s.size() || ((unsigned char)s[i + k] >> 6) != 2)
				return false;
		i += n + 1;
	}
	return true;
}

static std::string iniValue(const std::string &dir, const char *key)
{
	for (const char *name : { "Game.ini", "game.ini" }) {
		std::ifstream f(dir + "/" + name, std::ios::binary);
		if (!f)
			continue;
		std::string line;
		size_t kl = strlen(key);
		while (std::getline(f, line)) {
			if (line.size() >= 3 && (unsigned char)line[0] == 0xEF)
				line = line.substr(3);
			if (line.size() > kl && strncasecmp(line.c_str(), key, kl) == 0 && line[kl] == '=') {
				std::string v = line.substr(kl + 1);
				while (!v.empty() && (v.back() == '\r' || v.back() == ' '))
					v.pop_back();
				return v;
			}
		}
	}
	return "";
}

std::string gameTitle(const std::string &dir)
{
	std::string t = iniValue(dir, "Title");
	if (t.empty() || !validUtf8(t)) {
		t = dir;
		while (!t.empty() && t.back() == '/')
			t.pop_back();
		t = t.substr(t.find_last_of('/') + 1);
	}
	return t;
}

bool isOneShot(const std::string &dir)
{
	std::string t = gameTitle(dir);
	std::transform(t.begin(), t.end(), t.begin(), ::tolower);
	return t.find("oneshot") != std::string::npos || isDir(dir + "/Graphics/Journal");
}

std::string chooseGame(int &argc, char **argv)
{
	if (argc > 1 && argv[1][0] != '-' && isDir(argv[1])) {
		char buf[4096];
		std::string g = realpath(argv[1], buf) ? buf : argv[1];
		for (int i = 1; i + 1 < argc; i++)
			argv[i] = argv[i + 1];
		argc--;
		return g;
	}

	char cwd[4096];
	if (getcwd(cwd, sizeof(cwd)) && isGameDir(cwd) && env("MKXPZ_PICKER") != "1")
		return cwd;

	std::vector<std::string> roots = gameRoots();
	if (!roots.empty())
		mkdirs(roots.front());

	return runGamePicker();
}

/* ------------------------------------------------------------ config */

static std::string g_gameDir;

void applyConfig(Config &conf, const std::string &gameDir)
{
	g_gameDir = gameDir;
	std::string data = dataDir();
	bool oneshot = isOneShot(gameDir);

	/* No (usable) Game.ini: find the scripts like the Android analyzer. */
	if (conf.game.scripts.empty() || !isFile(gameDir + "/" + conf.game.scripts)) {
		static const struct { const char *file; int rgss; } cand[] = {
			{ "Data/Scripts.rxdata", 1 }, { "Data/xScripts.rxdata", 1 },
			{ "Data/Scripts.rvdata", 2 }, { "Data/Scripts.rvdata2", 3 },
		};
		for (auto &c : cand) {
			/* OneShot ships a dummy Data/Scripts.rxdata next to the real xScripts */
			if (oneshot && strcmp(c.file, "Data/Scripts.rxdata") == 0 && isFile(gameDir + "/Data/xScripts.rxdata"))
				continue;
			if (!isFile(gameDir + "/" + c.file))
				continue;
			conf.game.scripts = c.file;
			if (c.rgss != conf.rgssVersion) {
				conf.rgssVersion = c.rgss;
				if (c.rgss > 1 && conf.defScreenW == 640 && conf.defScreenH == 480) {
					conf.defScreenW = 544;
					conf.defScreenH = 416;
				}
			}
			Debug() << "Scripts (no Game.ini):" << c.file;
			break;
		}
	}
	if (conf.game.title.empty() || conf.game.title == "mkxp-z")
		conf.game.title = oneshot ? "OneShot" : gameTitle(gameDir);
	if (conf.windowTitle.empty() || conf.windowTitle == "mkxp-z")
		conf.windowTitle = conf.game.title;

	auto addPreload = [&](const std::string &p) {
		if (isFile(p) && std::find(conf.preloadScripts.begin(), conf.preloadScripts.end(), p) == conf.preloadScripts.end())
			conf.preloadScripts.push_back(p);
	};

	/* Same files the Android launcher preloads. */
	if (oneshot)
		addPreload(data + "/oneshot/oneshot_android.rb");
	else
		addPreload(data + "/patches/win32api.rb");

#if defined(__IPHONEOS__)
	conf.fullscreen = true;
#endif

	/* MIDI music: a General MIDI soundfont shipped with the engine, in the
	 * user folder, or the distro's (fluid-soundfont-gm, timgm6mb...) */
	if (conf.midi.soundFont.empty()) {
		const std::string cands[] = {
			data + "/soundfont.sf2", userDir() + "/soundfont.sf2",
			"/usr/share/sounds/sf2/default-GM.sf2", "/usr/share/sounds/sf2/FluidR3_GM.sf2",
			"/usr/share/sounds/sf2/TimGM6mb.sf2", "/usr/share/soundfonts/default.sf2",
			"/usr/share/soundfonts/FluidR3_GM.sf2",
		};
		for (auto &c : cands)
			if (isFile(c)) {
				conf.midi.soundFont = c;
				break;
			}
	}

	/* Ruby's standard library (mkxp-z clears $LOAD_PATH and only adds
	 * rubyLoadpath, or the game folder when that is empty) */
	if (conf.rubyLoadpaths.empty()) {
		std::vector<std::string> std;
		char *base = SDL_GetBasePath();
		if (base) {
			std::string b = base;
			SDL_free(base);
			for (const std::string &root : { b + "../lib/ruby", b + "mkxpz-data/ruby", data + "/ruby" }) {
				DIR *d = opendir(root.c_str());
				if (!d)
					continue;
				while (dirent *e = readdir(d)) {
					std::string v = e->d_name;
					if (v.size() > 2 && isdigit((unsigned char)v[0]) && isDir(root + "/" + v)) {
						std.push_back(root + "/" + v);
						DIR *a = opendir((root + "/" + v).c_str());
						while (a && (e = readdir(a)))
							if (strstr(e->d_name, "-linux") || strstr(e->d_name, "-darwin"))
								std.push_back(root + "/" + v + "/" + e->d_name);
						if (a)
							closedir(a);
					}
				}
				closedir(d);
				if (!std.empty())
					break;
			}
		}
		if (!std.empty()) {
			conf.rubyLoadpaths.push_back(gameDir);
			conf.rubyLoadpaths.insert(conf.rubyLoadpaths.end(), std.begin(), std.end());
		}
	}

	TouchOverlay::init(gameDir, userDir() + "/touch", oneshot);
	if (oneshot)
		TouchOverlay::setJournalAvailable(isFile(documentsDir() + "/My Games/Oneshot/_______.exe"));

	Debug() << "Game folder:" << gameDir;
	Debug() << "Engine data:" << data;
}

/* ------------------------------------------------------------ bridge */

static std::mutex g_mtx;
static std::string g_yes = "Yes", g_no = "No";
static std::string g_journalPage, g_journalLang;
static std::string g_wallpaperBackup;

static std::string playerName()
{
	std::string n = env("MKXPZ_PLAYER_NAME");
#if !defined(_WIN32) && !defined(__IPHONEOS__)
	if (n.empty()) {
		struct passwd *pw = getpwuid(getuid());
		if (pw && pw->pw_gecos && *pw->pw_gecos) {
			n = pw->pw_gecos;
			n = n.substr(0, n.find(','));
			n = n.substr(0, n.find(' '));
		}
		if (n.empty() && pw && pw->pw_name)
			n = pw->pw_name;
		if (!n.empty())
			n[0] = (char)toupper((unsigned char)n[0]);
	}
#endif
	return n.empty() ? "Player" : n;
}

static std::string locale()
{
	SDL_Locale *l = SDL_GetPreferredLocales();
	std::string r = "en_US";
	if (l && l[0].language) {
		r = l[0].language;
		if (l[0].country)
			r += std::string("_") + l[0].country;
	}
	if (l)
		SDL_free(l);
	return r;
}

static std::string ensure(const std::string &d)
{
	mkdirs(d);
	return d;
}

static std::string shellQuote(const std::string &s)
{
	std::string r = "'";
	for (char c : s) {
		if (c == '\'')
			r += "'\\''";
		else
			r += c;
	}
	return r + "'";
}

static bool haveCommand(const char *cmd)
{
#if defined(__IPHONEOS__)
	(void)cmd;
	return false;
#else
	std::string c = std::string("command -v ") + cmd + " >/dev/null 2>&1";
	return system(c.c_str()) == 0;
#endif
}

static std::string capture(const std::string &cmd)
{
#if defined(__IPHONEOS__)
	(void)cmd;
	return "";
#else
	std::string out;
	FILE *p = popen(cmd.c_str(), "r");
	if (!p)
		return out;
	char buf[512];
	while (fgets(buf, sizeof(buf), p))
		out += buf;
	pclose(p);
	while (!out.empty() && (out.back() == '\n' || out.back() == '\r'))
		out.pop_back();
	return out;
#endif
}

static void run(const std::string &cmd)
{
#if !defined(__IPHONEOS__)
	if (system(cmd.c_str()) != 0)
		Debug() << "command failed:" << cmd;
#else
	(void)cmd;
#endif
}

static std::string msgbox(const std::string &arg)
{
	size_t nl = arg.find('\n');
	int type = atoi(arg.substr(0, nl).c_str());
	std::string text = nl == std::string::npos ? "" : arg.substr(nl + 1);

	std::string yes, no;
	{
		std::lock_guard<std::mutex> lk(g_mtx);
		yes = g_yes;
		no = g_no;
	}

	SDL_MessageBoxButtonData yn[2] = {
		{ SDL_MESSAGEBOX_BUTTON_RETURNKEY_DEFAULT, 1, yes.c_str() },
		{ SDL_MESSAGEBOX_BUTTON_ESCAPEKEY_DEFAULT, 0, no.c_str() },
	};
	SDL_MessageBoxButtonData ok[1] = {
		{ SDL_MESSAGEBOX_BUTTON_RETURNKEY_DEFAULT | SDL_MESSAGEBOX_BUTTON_ESCAPEKEY_DEFAULT, 1, "OK" },
	};

	SDL_MessageBoxData d = {};
	d.flags = type == 3 ? SDL_MESSAGEBOX_ERROR : type == 2 ? SDL_MESSAGEBOX_WARNING : SDL_MESSAGEBOX_INFORMATION;
	d.window = SDL_GL_GetCurrentWindow();
	d.title = "";
	d.message = text.c_str();
	d.numbuttons = type == 1 ? 2 : 1;
	d.buttons = type == 1 ? yn : ok;

	int pressed = 1;
	if (SDL_ShowMessageBox(&d, &pressed) != 0) {
		Debug() << "msgbox:" << text;
		pressed = 1;
	}
	return pressed == 1 ? "1" : "0";
}

static std::string textInput(const std::string &arg)
{
	size_t nl = arg.find('\n');
	std::string prompt = arg.substr(0, nl);
	std::string def = nl == std::string::npos ? "" : arg.substr(nl + 1);
	if (haveCommand("zenity")) {
		std::string r = capture("zenity --entry --text=" + shellQuote(prompt) + " --entry-text=" + shellQuote(def) + " 2>/dev/null");
		if (!r.empty())
			return r;
	} else if (haveCommand("kdialog")) {
		std::string r = capture("kdialog --inputbox " + shellQuote(prompt) + " " + shellQuote(def) + " 2>/dev/null");
		if (!r.empty())
			return r;
	}
	return def;
}

/* Desktop wallpaper: GNOME / Phosh (gsettings) and Plasma (Mobile). */
static void wallpaperSet(const std::string &arg)
{
	std::string path = arg.substr(0, arg.find('\n'));
	if (path.empty() || !isFile(path))
		return;
	if (haveCommand("gsettings")) {
		if (g_wallpaperBackup.empty())
			g_wallpaperBackup = capture("gsettings get org.gnome.desktop.background picture-uri");
		std::string uri = shellQuote("file://" + path);
		run("gsettings set org.gnome.desktop.background picture-uri " + uri);
		run("gsettings set org.gnome.desktop.background picture-uri-dark " + uri + " 2>/dev/null");
		run("gsettings set org.gnome.desktop.background picture-options scaled");
	} else if (haveCommand("plasma-apply-wallpaperimage")) {
		run("plasma-apply-wallpaperimage " + shellQuote(path) + " >/dev/null 2>&1");
	}
}

static void wallpaperReset()
{
	if (!g_wallpaperBackup.empty() && haveCommand("gsettings")) {
		run("gsettings set org.gnome.desktop.background picture-uri " + g_wallpaperBackup);
		run("gsettings set org.gnome.desktop.background picture-uri-dark " + g_wallpaperBackup + " 2>/dev/null");
		g_wallpaperBackup.clear();
	}
}

static void shake()
{
#if !defined(__IPHONEOS__)
	SDL_Window *w = SDL_GL_GetCurrentWindow();
	if (!w || (SDL_GetWindowFlags(w) & (SDL_WINDOW_FULLSCREEN | SDL_WINDOW_MAXIMIZED)))
		return;
	int x, y;
	SDL_GetWindowPosition(w, &x, &y);
	for (int i = 0; i < 12; i++) {
		SDL_SetWindowPosition(w, x + ((i % 2) ? 8 : -8), y + ((i % 3) - 1) * 4);
		SDL_Delay(16);
	}
	SDL_SetWindowPosition(w, x, y);
#endif
}

std::string bridge(const std::string &cmd, const std::string &arg)
{
	if (cmd == "user_name")
		return playerName();
	if (cmd == "lang" || cmd == "steam_lang")
		return locale();
	if (cmd == "save_path") {
#if defined(__IPHONEOS__)
		return ensure(home() + "/Library/Application Support/OneShot");
#else
		return ensure(confinedName().empty() ? xdgData() + "/Oneshot" : userDir() + "/Oneshot");
#endif
	}
	if (cmd == "docs_path")
		return ensure(documentsDir());
	if (cmd == "game_path")
		return ensure(documentsDir() + "/My Games");
	if (cmd == "desktop_path") {
#if defined(__IPHONEOS__)
		return ensure(documentsDir() + "/Desktop");
#else
		std::string d = home() + "/Desktop";
		return ensure(isDir(d) && confinedName().empty() ? d : documentsDir() + "/Desktop");
#endif
	}
	if (cmd == "set_yes_no") {
		std::lock_guard<std::mutex> lk(g_mtx);
		size_t nl = arg.find('\n');
		g_yes = arg.substr(0, nl);
		if (nl != std::string::npos)
			g_no = arg.substr(nl + 1);
		return "";
	}
	if (cmd == "msgbox")
		return msgbox(arg);
	if (cmd == "text_input")
		return textInput(arg);
	if (cmd == "achievement" || cmd == "toast" || cmd == "obscure_hint") {
		Debug() << cmd << ":" << arg;
		return "";
	}
	if (cmd == "gamepad") {
		TouchOverlay::setGameWantsVisible(arg == "1");
		return "";
	}
	if (cmd == "shake") {
		shake();
		return "";
	}
	if (cmd == "wallpaper_set") {
		wallpaperSet(arg);
		return "";
	}
	if (cmd == "wallpaper_reset") {
		wallpaperReset();
		return "";
	}
	if (cmd == "journal_set" || cmd == "journal_lang") {
		std::lock_guard<std::mutex> lk(g_mtx);
		(cmd == "journal_set" ? g_journalPage : g_journalLang) = arg;
		TouchOverlay::setJournal(g_gameDir, g_journalLang, g_journalPage);
		TouchOverlay::setJournalAvailable(true);
		return "";
	}
	if (cmd == "journal_active")
		return TouchOverlay::journalOpen() ? "1" : "0";
	/* allow_exit, vibrate, fps: nothing to do here */
	return "";
}

}
