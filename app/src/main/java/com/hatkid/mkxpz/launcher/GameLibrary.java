package com.hatkid.mkxpz.launcher;

import android.content.Context;

import com.hatkid.mkxpz.AppPaths;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Finds the games available to the launcher. */
public final class GameLibrary
{
    private GameLibrary() {}

    public static List<GameInfo> scan(Context ctx, boolean includeTraditional)
    {
        List<GameInfo> out = new ArrayList<>();

        // 1. Games copied into the app storage (SAF / ZIP imports)
        File[] internal = AppPaths.games(ctx).listFiles();
        if (internal != null) {
            for (File d : internal) {
                if (d.isDirectory()) {
                    GameInfo g = GameInfo.detect(d, GameInfo.Source.INTERNAL);
                    if (g == null && new File(d, ".mkxpz-importing").exists()) {
                        // interrupted import that never got the game files
                        g = GameInfo.detectIncomplete(d);
                    }
                    if (g != null)
                        out.add(g);
                }
            }
        }

        // 2. Traditional folder: /storage/emulated/0/mkxp-z
        if (includeTraditional) {
            File trad = AppPaths.traditional();
            if (trad.isDirectory()) {
                GameInfo root = GameInfo.detect(trad, GameInfo.Source.TRADITIONAL);
                if (root != null) {
                    out.add(root);
                } else {
                    File[] sub = trad.listFiles();
                    if (sub != null) {
                        for (File d : sub) {
                            GameInfo g = GameInfo.detect(d, GameInfo.Source.TRADITIONAL);
                            if (g != null)
                                out.add(g);
                        }
                    }
                }
            }
        }

        Collections.sort(out, (a, b) -> a.title.compareToIgnoreCase(b.title));
        return out;
    }
}
