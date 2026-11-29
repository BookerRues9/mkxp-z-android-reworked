/*
 * touchoverlay.h
 *
 * On-screen touch controls for the platforms without the Java launcher
 * (iOS / iPadOS, Linux phones and tablets). Same layout file format as the
 * Android app (files/touch/<id>.json), so a layout made in the Android
 * editor can be copied over as <game>/mkxpz-touch.json.
 *
 * The event thread feeds finger events in, the GL thread draws the
 * overlay right before every buffer swap.
 */

#pragma once

#include <SDL.h>
#include <string>

namespace TouchOverlay
{

/* Main thread, before the event loop starts. */
void init(const std::string &gameDir, const std::string &layoutDir, bool oneshot);

/* Event thread. Returns true when the event was used by the overlay
 * (the game must not see it as a click). */
bool handleEvent(const SDL_Event &e, SDL_Window *win, uint8_t *keyStates);

/* "gamepad" bridge command: the game asks to hide/show the controls. */
void setGameWantsVisible(bool visible);

/* OneShot journal (the _______.exe window on PC). */
void setJournal(const std::string &gameDir, const std::string &lang, const std::string &page);
void setJournalAvailable(bool available);
bool journalOpen();

/* GL thread, screen framebuffer bound. */
void draw(int drawableW, int drawableH);

void shutdownGL();

}
