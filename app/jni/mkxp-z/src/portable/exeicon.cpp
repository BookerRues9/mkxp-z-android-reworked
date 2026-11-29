/*
 * exeicon.cpp
 *
 * The game's icon from its Windows .exe (PE resources RT_GROUP_ICON /
 * RT_ICON), for the game picker. C++ version of the Android launcher's
 * ExeIcon.java.
 */

#include "exeicon.h"

#include <SDL_image.h>

#include <algorithm>
#include <cctype>
#include <cstdint>
#include <cstring>
#include <dirent.h>
#include <fstream>
#include <sys/stat.h>
#include <vector>

namespace Portable
{

typedef std::vector<uint8_t> Bytes;

static uint32_t u16(const Bytes &b, size_t o) { return o + 1 < b.size() ? (uint32_t)(b[o] | b[o + 1] << 8) : 0; }
static uint32_t u32(const Bytes &b, size_t o) { return u16(b, o) | u16(b, o + 2) << 16; }

struct Pe
{
	std::ifstream f;
	uint32_t rsrc = 0;
	struct Sec { uint32_t va, vsize, raw, rawSize; };
	std::vector<Sec> secs;
	bool ok = false;

	Bytes read(int64_t off, uint32_t n)
	{
		Bytes b;
		if (off < 0 || n > (8u << 20))
			return b;
		b.resize(n);
		f.clear();
		f.seekg(off);
		f.read(reinterpret_cast<char *>(b.data()), n);
		if ((uint32_t)f.gcount() != n)
			b.clear();
		return b;
	}

	explicit Pe(const std::string &path) : f(path, std::ios::binary)
	{
		Bytes dos = read(0, 64);
		if (dos.size() < 64 || dos[0] != 'M' || dos[1] != 'Z')
			return;
		uint32_t pe = u32(dos, 0x3c);
		Bytes h = read(pe, 24);
		if (h.size() < 24 || h[0] != 'P' || h[1] != 'E')
			return;
		uint32_t nsec = u16(h, 6), optSize = u16(h, 20);
		Bytes opt = read(pe + 24, optSize);
		uint32_t dd = u16(opt, 0) == 0x20b ? 112 : 96;
		if (dd + 24 <= opt.size())
			rsrc = u32(opt, dd + 16);
		Bytes st = read(pe + 24 + optSize, nsec * 40);
		for (uint32_t i = 0; i < nsec && st.size() >= (i + 1) * 40; i++) {
			size_t o = i * 40;
			secs.push_back({ u32(st, o + 12), u32(st, o + 8), u32(st, o + 20), u32(st, o + 16) });
		}
		ok = rsrc != 0;
	}

	int64_t off(uint32_t rva)
	{
		for (auto &s : secs) {
			uint32_t size = std::max(s.vsize, s.rawSize);
			if (rva >= s.va && rva < s.va + size)
				return (int64_t)s.raw + (rva - s.va);
		}
		return -1;
	}

	/* entries of a resource directory: {id or -1, offset (bit 31: subdir)} */
	std::vector<std::pair<int64_t, uint32_t> > dir(uint32_t dirOff)
	{
		std::vector<std::pair<int64_t, uint32_t> > out;
		int64_t base = off(rsrc);
		Bytes h = read(base + dirOff, 16);
		if (h.size() < 16)
			return out;
		uint32_t n = u16(h, 12) + u16(h, 14);
		if (n > 4096)
			return out;
		Bytes e = read(base + dirOff + 16, n * 8);
		for (uint32_t i = 0; i < n && e.size() >= (i + 1) * 8; i++) {
			uint32_t name = u32(e, i * 8);
			out.push_back(std::make_pair((name & 0x80000000u) ? -1 : (int64_t)name, u32(e, i * 8 + 4)));
		}
		return out;
	}

	Bytes leaf(uint32_t entry)
	{
		for (int depth = 0; (entry & 0x80000000u) && depth < 4; depth++) {
			auto d = dir(entry & 0x7fffffffu);
			if (d.empty())
				return Bytes();
			entry = d[0].second;
		}
		Bytes de = read(off(rsrc) + entry, 16);
		if (de.size() < 16)
			return Bytes();
		return read(off(u32(de, 0)), u32(de, 4));
	}

	bool typeDir(uint32_t type, uint32_t &sub)
	{
		for (auto &e : dir(0))
			if (e.first == (int64_t)type && (e.second & 0x80000000u)) {
				sub = e.second & 0x7fffffffu;
				return true;
			}
		return false;
	}

	Bytes find(uint32_t type, int64_t id)
	{
		uint32_t sub;
		if (!typeDir(type, sub))
			return Bytes();
		for (auto &e : dir(sub))
			if (id < 0 || e.first == id)
				return leaf(e.second);
		return Bytes();
	}
};

static uint32_t palette(const Bytes &d, size_t pal, uint32_t i)
{
	size_t o = pal + i * 4;
	if (o + 3 >= d.size())
		return 0xff000000;
	return 0xff000000u | d[o + 2] << 16 | d[o + 1] << 8 | d[o];
}

/* BITMAPINFOHEADER icon image (XOR + AND masks) -> ARGB surface */
static SDL_Surface *decodeDib(const Bytes &d)
{
	if (d.size() < 40 || u32(d, 0) < 40)
		return 0;
	uint32_t hs = u32(d, 0);
	int w = (int)u32(d, 4), h = (int)u32(d, 8) / 2;
	uint32_t bpp = u16(d, 14);
	if (w <= 0 || h <= 0 || w > 512 || h > 512)
		return 0;
	uint32_t colors = u32(d, 32);
	if (colors == 0 && bpp <= 8)
		colors = 1u << bpp;
	size_t pal = hs;
	size_t xr = pal + (bpp <= 8 ? colors * 4 : 0);
	size_t stride = ((w * bpp + 31) / 32) * 4, andStride = ((w + 31) / 32) * 4;
	size_t an = xr + stride * h;
	if (an > d.size())
		return 0;
	bool hasAnd = an + andStride * h <= d.size();

	SDL_Surface *s = SDL_CreateRGBSurfaceWithFormat(0, w, h, 32, SDL_PIXELFORMAT_ARGB8888);
	if (!s)
		return 0;
	uint32_t *px = static_cast<uint32_t *>(s->pixels);
	int pitch = s->pitch / 4;
	bool anyAlpha = false;
	for (int y = 0; y < h; y++) {
		size_t row = xr + (size_t)(h - 1 - y) * stride;
		for (int x = 0; x < w; x++) {
			uint32_t c;
			switch (bpp) {
			case 32: { size_t o = row + x * 4; c = d[o + 3] << 24 | d[o + 2] << 16 | d[o + 1] << 8 | d[o]; anyAlpha |= (c >> 24) != 0; break; }
			case 24: { size_t o = row + x * 3; c = 0xff000000u | d[o + 2] << 16 | d[o + 1] << 8 | d[o]; break; }
			case 8: c = palette(d, pal, d[row + x]); break;
			case 4: c = palette(d, pal, (d[row + x / 2] >> ((x & 1) == 0 ? 4 : 0)) & 0xf); break;
			case 1: c = palette(d, pal, (d[row + x / 8] >> (7 - (x & 7))) & 1); break;
			default: SDL_FreeSurface(s); return 0;
			}
			px[y * pitch + x] = c;
		}
	}
	if (hasAnd && !(bpp == 32 && anyAlpha))
		for (int y = 0; y < h; y++) {
			size_t row = an + (size_t)(h - 1 - y) * andStride;
			for (int x = 0; x < w; x++) {
				bool transparent = (d[row + x / 8] >> (7 - (x & 7))) & 1;
				uint32_t &p = px[y * pitch + x];
				p = transparent ? 0 : (p | 0xff000000u);
			}
		}
	return s;
}

static SDL_Surface *extract(const std::string &exe)
{
	Pe pe(exe);
	if (!pe.ok)
		return 0;
	Bytes group = pe.find(14, -1);
	if (group.size() < 6)
		return 0;
	uint32_t count = u16(group, 4);
	int bestScore = -1;
	uint32_t bestId = 0;
	for (uint32_t i = 0; i < count && 6 + (i + 1) * 14 <= group.size(); i++) {
		size_t o = 6 + i * 14;
		int w = group[o] ? group[o] : 256;
		int score = std::min(w, 256) * 64 + (int)u16(group, o + 6);
		if (score > bestScore) {
			bestScore = score;
			bestId = u16(group, o + 12);
		}
	}
	if (bestScore < 0)
		return 0;
	Bytes img = pe.find(3, bestId);
	if (img.size() < 8)
		return 0;
	if (img[0] == 0x89 && img[1] == 'P' && img[2] == 'N' && img[3] == 'G')
		return IMG_Load_RW(SDL_RWFromConstMem(img.data(), (int)img.size()), 1);
	return decodeDib(img);
}

static std::string lower(std::string s)
{
	std::transform(s.begin(), s.end(), s.begin(), ::tolower);
	return s;
}

static std::string alnum(const std::string &s)
{
	std::string r;
	for (char c : lower(s))
		if (isalnum((unsigned char)c))
			r += c;
	return r;
}

SDL_Surface *gameExeIcon(const std::string &dir, const std::string &title)
{
	static const char *skip[] = { "steamshim", "unins", "setup", "dxsetup", "vcredist", "crash",
	                              "update", "config", "launcher_helper", "_______" };
	DIR *d = opendir(dir.c_str());
	if (!d)
		return 0;
	struct Cand { std::string path; int rank; off_t size; };
	std::vector<Cand> exes;
	std::string t = alnum(title);
	while (dirent *e = readdir(d)) {
		std::string n = lower(e->d_name);
		if (n.size() < 5 || n.compare(n.size() - 4, 4, ".exe") != 0)
			continue;
		bool bad = false;
		for (const char *s : skip)
			bad |= n.compare(0, strlen(s), s) == 0;
		if (bad)
			continue;
		std::string p = dir + "/" + e->d_name;
		struct stat st;
		if (stat(p.c_str(), &st) != 0 || !S_ISREG(st.st_mode))
			continue;
		std::string b = alnum(n.substr(0, n.size() - 4));
		int rank = n == "game.exe" ? 0 : (!t.empty() && !b.empty() && (t.find(b) != std::string::npos || b.find(t) != std::string::npos)) ? 1 : 2;
		exes.push_back({ p, rank, st.st_size });
	}
	closedir(d);
	std::sort(exes.begin(), exes.end(), [](const Cand &a, const Cand &b) {
		return a.rank != b.rank ? a.rank < b.rank : a.size > b.size;
	});
	for (auto &c : exes)
		if (SDL_Surface *s = extract(c.path))
			return s;
	return 0;
}

}
