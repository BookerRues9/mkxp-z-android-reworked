/*
 * exeicon.h
 *
 * Icon of a game, read from its Windows .exe (Game.exe first).
 */

#pragma once

#include <SDL.h>
#include <string>

namespace Portable
{

/* NULL if there is no .exe with an icon. Caller frees the surface. */
SDL_Surface *gameExeIcon(const std::string &dir, const std::string &title);

}
