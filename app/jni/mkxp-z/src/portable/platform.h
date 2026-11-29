/*
 * platform.h
 *
 * Everything the Android Java launcher does, for the platforms that run
 * the engine on its own (iOS / iPadOS, Linux phones, tablets and PCs):
 * where games live, the game picker, per-game setup (OneShot preloads,
 * touch controls) and the OneShot "bridge" commands (message boxes,
 * wallpaper, journal...).
 */

#pragma once

#include <string>
#include <vector>

struct Config;

namespace Portable
{

/* Folders searched for games, first one is where new games should go
 * (created if missing). */
std::vector<std::string> gameRoots();

/* Read-only data shipped with the engine (oneshot/, patches/). */
std::string dataDir();

/* Writable per-user folder (touch layouts, caches). */
std::string userDir();

/* argv[1] or the current folder if it is a game, else the game picker.
 * Empty string: the player closed the picker. Removes the game path from
 * argv so Config::read does not see it. */
std::string chooseGame(int &argc, char **argv);

/* Implemented in gamepicker.cpp */
std::string runGamePicker();

bool isGameDir(const std::string &dir);
std::string gameTitle(const std::string &dir);
bool isOneShot(const std::string &dir);

/* After Config::read: preload scripts, touch controls. */
void applyConfig(Config &conf, const std::string &gameDir);

/* Android.bridge(cmd, arg) equivalent. May block (message boxes). */
std::string bridge(const std::string &cmd, const std::string &arg);

}
