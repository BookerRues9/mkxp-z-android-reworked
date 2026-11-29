# encoding: utf-8
#
# OneShot (Steam / itch.io PC version) compatibility layer for mkxp-z Android
# ---------------------------------------------------------------------------
# The PC release of OneShot runs on a modified mkxp ("mkxp-oneshot") that adds
# the Oneshot, Steam, Journal, Wallpaper, Niko and Screen modules plus some
# Graphics/Audio/Input/Sprite extensions. This preload script recreates them
# on top of mkxp-z, adapting the PC-only features to Android:
#
#   PC                               Android
#   --------------------------------------------------------------------------
#   Windows user name                player name from the launcher settings,
#                                    or the device name ("Galaxy S24"...)
#   %APPDATA%\Oneshot                getFilesDir()/saves/OneShot
#   Documents, Documents\My Games    getFilesDir()/home/Documents(/My Games),
#                                    reachable from the file manager and the
#                                    system "Files" app (DocumentsProvider)
#   message boxes                    Android dialogs
#   _______.exe (journal window)     floating journal panel (clover button)
#   desktop wallpaper                device wallpaper (opt-in) or ☰ → Desktop
#   window shake                     screen shake + vibration
#   moving the window to "obscure"   wiping the screen with your finger
#   Niko leaving the window          Niko walks off the screen
#   Steam achievements               saved locally + toast
#
# Loaded through the "preloadScript" option, before Data/xScripts.rxdata.

module OneshotAndroid
  def self.call(cmd, arg = "")
    Android.bridge(cmd.to_s, arg.to_s).to_s.force_encoding("UTF-8")
  rescue StandardError => e
    puts "OneshotAndroid.call(#{cmd}) failed: #{e}"
    ""
  end

  def self.ensure_dir(path)
    parts = path.split("/")
    cur = ""
    parts.each do |p|
      next if p.empty?
      cur += "/" + p
      Dir.mkdir(cur) unless File.directory?(cur)
    end
    path
  rescue StandardError
    path
  end

  # Language code that OneShot's own language list understands
  # (keys of Languages/language_fonts.ini), from the device locale.
  def self.game_language
    keys = []
    if FileTest.exist?("Languages/language_fonts.ini")
      File.readlines("Languages/language_fonts.ini").each do |l|
        k = l.split("=", 2)[0].to_s.strip
        keys << k unless k.empty?
      end
    end
    keys = ["en"] if keys.empty?
    loc = call("lang")                       # e.g. "es_CO", "zh_TW", "pt_PT"
    lang, region = loc.split("_", 2)
    lang = lang.to_s.downcase
    candidates = []
    candidates << "#{lang}_#{region.to_s.upcase}" if region && !region.empty?
    candidates << lang
    candidates << "pt_BR" if lang == "pt"
    candidates << "zh_CN" if lang == "zh"
    candidates.each { |c| return c if keys.include?(c) }
    keys.include?("en") ? "en" : keys.first
  end

  @frames = 0

  # Called every frame (see Graphics.update below)
  def self.tick
    OneshotObscure.update
    @frames += 1
    if @frames >= 60
      @frames = 0
      call("fps", Graphics.average_frame_rate.round.to_s) rescue nil
    end
  end
end

# -------------------------------------------------------------------- Oneshot
module Oneshot
  module Msg
    INFO  = 0
    YESNO = 1
    WARN  = 2
    ERR   = 3
  end

  OS        = "android"
  DE        = ""
  USER_NAME = OneshotAndroid.call("user_name").freeze
  LANG      = OneshotAndroid.game_language.freeze
  SAVE_PATH = OneshotAndroid.ensure_dir(OneshotAndroid.call("save_path")).freeze
  DOCS_PATH = OneshotAndroid.ensure_dir(OneshotAndroid.call("docs_path")).freeze
  GAME_PATH = OneshotAndroid.ensure_dir(OneshotAndroid.call("game_path")).freeze
  JOURNAL   = "_______.exe"

  @allow_exit = true
  @exiting = false

  class << self
    def set_yes_no(yes, no)
      OneshotAndroid.call("set_yes_no", "#{yes}\n#{no}")
    end

    # Returns true/false for YESNO boxes, true otherwise
    def msgbox(type, text)
      r = OneshotAndroid.call("msgbox", "#{type.to_i}\n#{text}")
      type.to_i == Msg::YESNO ? (r == "1") : true
    end

    def textinput(prompt = "", default = "")
      OneshotAndroid.call("text_input", "#{prompt}\n#{default}")
    end

    def allow_exit(value)
      @allow_exit = value ? true : false
      OneshotAndroid.call("allow_exit", @allow_exit ? "1" : "0")
    end

    def exiting(value)
      @exiting = value ? true : false
    end

    def shake
      OneshotAndroid.call("shake")
    end

    def crc32(str)
      Android.crc32(str.to_s)
    end

    def reset_obscured
      OneshotObscure.reset
    end

    def obscured_cleared?
      OneshotObscure.cleared?
    end
  end
end

# ---------------------------------------------------------------------- Steam
module Steam
  USER_NAME = Oneshot::USER_NAME
  LANG      = Oneshot::LANG

  @file = File.join(Oneshot::SAVE_PATH, "achievements.txt")
  @unlocked = nil

  class << self
    def enabled?
      true
    end

    def unlocked
      return @unlocked if @unlocked
      @unlocked = []
      if File.exist?(@file)
        @unlocked = File.readlines(@file).map(&:strip).reject(&:empty?)
      end
      @unlocked
    end

    def unlocked?(name)
      unlocked.include?(name.to_s)
    end

    def unlock(name)
      name = name.to_s
      return if unlocked?(name)
      unlocked << name
      File.open(@file, "w") { |f| f.puts(unlocked) } rescue nil
      pretty = name.split("_").map(&:capitalize).join(" ")
      OneshotAndroid.call("achievement", pretty)
    end

    def lock(name)
      unlocked.delete(name.to_s)
      File.open(@file, "w") { |f| f.puts(unlocked) } rescue nil
    end
  end
end

# -------------------------------------------------------------------- Journal
module Journal
  class << self
    def set(name)
      OneshotAndroid.call("journal_set", name.to_s)
    end

    def setLang(lang)
      OneshotAndroid.call("journal_lang", lang.to_s)
    end

    def active?
      OneshotAndroid.call("journal_active") == "1"
    end
  end
end

# ------------------------------------------------------------------ Wallpaper
# (OneShot's scripts add set_persistent / reset_persistent to this module)
module Wallpaper
  class << self
    def set(name, color = 0)
      path = nil
      ["Wallpaper/#{name}.png", "Wallpaper/#{name}.bmp"].each do |p|
        if File.exist?(p)
          path = File.expand_path(p)
          break
        end
      end
      return unless path
      OneshotAndroid.call("wallpaper_set", "#{path}\n#{color.to_i}")
    end

    def reset
      OneshotAndroid.call("wallpaper_reset")
    end
  end
end

# ----------------------------------------------------------------------- Niko
# Ending: on PC Niko walks out of the game window onto the desktop.
# Here Niko walks off the bottom of the screen.
module Niko
  def self.get_ready
  end

  def self.do_your_thing
    name = ($game_player && $game_player.character_name.to_s != "") ? $game_player.character_name : "niko"
    bmp = RPG::Cache.character(name, 0) rescue nil
    return unless bmp
    cw = bmp.width / 4
    ch = bmp.height / 4
    x = $game_player ? $game_player.screen_x - cw / 2 : (Graphics.width - cw) / 2
    y = $game_player ? $game_player.screen_y - ch : (Graphics.height - ch) / 2
    spr = Sprite.new
    spr.bitmap = bmp
    spr.z = 99_999
    $game_player.transparent = true if $game_player.respond_to?(:transparent=)
    frame = 0
    OneshotAndroid.call("vibrate", "60")
    while y < Graphics.height + 8
      spr.src_rect.set(((frame / 8) % 4) * cw, 0, cw, ch)
      spr.x = x
      spr.y = y
      y += 2
      frame += 1
      Graphics.update
    end
    spr.dispose
  end
end

# --------------------------------------------------------------------- Screen
# Only used by OneShot's test map.
module Screen
  def self.start; end
  def self.finish; end
  def self.set(_name); end
end

# ------------------------------------------------------- "obscured" (film puzzle)
# On PC the film sprite is revealed where the game window was covered by other
# windows or moved off-screen. On Android you reveal it by wiping the screen.
module OneshotObscure
  CELL = 32
  @sprites = []
  @grid = nil
  @cols = 0
  @rows = 0
  @count = 0

  class << self
    def reset
      @cols = (Graphics.width + CELL - 1) / CELL
      @rows = (Graphics.height + CELL - 1) / CELL
      @grid = Array.new(@cols * @rows, false)
      @count = 0
      @sprites.each { |s| s[:display].clear rescue nil }
    end

    def register(sprite)
      return if @sprites.any? { |s| s[:sprite].equal?(sprite) }
      src = sprite.bitmap
      return unless src
      reset unless @grid
      display = Bitmap.new(src.width, src.height)
      sprite.bitmap = display
      @sprites << { sprite: sprite, src: src, display: display }
      redraw_all
      OneshotAndroid.call("gamepad", "0") # all of the screen must be reachable
      OneshotAndroid.call("obscure_hint")
    end

    def unregister(sprite)
      @sprites.reject! do |s|
        if s[:sprite].equal?(sprite)
          s[:display].dispose rescue nil
          true
        end
      end
      OneshotAndroid.call("gamepad", "1") if @sprites.empty?
    end

    def cleared?
      return false unless @grid
      # a few cells under the system bars / corners are hard to reach
      @count >= (@grid.size * 0.94).ceil
    end

    def update
      return if @sprites.empty?
      @sprites.dup.each { |s| unregister(s[:sprite]) if s[:sprite].disposed? }
      return if @sprites.empty?
      touches = Android.touches
      return if touches.empty?
      touches.each do |(tx, ty)|
        cx = tx / CELL
        cy = ty / CELL
        (-1..1).each do |dy|
          (-1..1).each do |dx|
            reveal(cx + dx, cy + dy)
          end
        end
      end
    end

    def reveal(cx, cy)
      return if cx < 0 || cy < 0 || cx >= @cols || cy >= @rows
      i = cy * @cols + cx
      return if @grid[i]
      @grid[i] = true
      @count += 1
      @sprites.each { |s| draw_cell(s, cx, cy) }
    end

    def redraw_all
      return unless @grid
      @grid.each_with_index do |v, i|
        next unless v
        @sprites.each { |s| draw_cell(s, i % @cols, i / @cols) }
      end
    end

    def draw_cell(s, cx, cy)
      spr = s[:sprite]
      bx = cx * CELL - spr.x + spr.ox
      by = cy * CELL - spr.y + spr.oy
      rect = Rect.new(bx, by, CELL, CELL)
      s[:display].blt(bx, by, s[:src], rect)
    end
  end
end

class Sprite
  def obscured=(value)
    @__oneshot_obscured = value ? true : false
    if @__oneshot_obscured
      OneshotObscure.register(self)
    else
      OneshotObscure.unregister(self)
    end
  end

  def obscured
    @__oneshot_obscured || false
  end
end

# ------------------------------------------------------------------- Graphics
module Graphics
  class << self
    alias_method :__oneshot_update, :update
    def update
      OneshotAndroid.tick
      __oneshot_update
    end

    # Always fullscreen on Android: report windowed so OneShot never toggles
    # the window mode around desktop puzzles ($console stays false).
    def fullscreen
      false
    end

    def fullscreen=(_value)
    end

    attr_accessor :smooth
  end
end
Graphics.smooth = false

# ---------------------------------------------------------------------- Audio
# OneShot has global BGM and SFX volume settings (0..100).
module Audio
  @bgm_volume = 100
  @sfx_volume = 100
  @last_bgm = nil
  @last_bgs = nil

  class << self
    attr_reader :bgm_volume, :sfx_volume

    alias_method :__os_bgm_play, :bgm_play
    alias_method :__os_bgm_stop, :bgm_stop
    alias_method :__os_bgm_fade, :bgm_fade
    alias_method :__os_bgs_play, :bgs_play
    alias_method :__os_bgs_stop, :bgs_stop
    alias_method :__os_bgs_fade, :bgs_fade
    alias_method :__os_me_play, :me_play
    alias_method :__os_se_play, :se_play

    def __scale(vol, master)
      (vol.to_i * master / 100.0).round
    end

    def bgm_play(name, volume = 100, pitch = 100, *rest)
      @last_bgm = [name, volume, pitch, *rest]
      __os_bgm_play(name, __scale(volume, @bgm_volume), pitch, *rest)
    end

    def bgm_stop(*args)
      @last_bgm = nil
      __os_bgm_stop(*args)
    end

    def bgm_fade(*args)
      @last_bgm = nil
      __os_bgm_fade(*args)
    end

    def bgs_play(name, volume = 100, pitch = 100, *rest)
      @last_bgs = [name, volume, pitch, *rest]
      __os_bgs_play(name, __scale(volume, @sfx_volume), pitch, *rest)
    end

    def bgs_stop(*args)
      @last_bgs = nil
      __os_bgs_stop(*args)
    end

    def bgs_fade(*args)
      @last_bgs = nil
      __os_bgs_fade(*args)
    end

    def me_play(name, volume = 100, pitch = 100, *rest)
      __os_me_play(name, __scale(volume, @bgm_volume), pitch, *rest)
    end

    def se_play(name, volume = 80, pitch = 100, *rest)
      __os_se_play(name, __scale(volume, @sfx_volume), pitch, *rest)
    end

    # Re-playing the same track only changes its volume in mkxp-z
    def bgm_volume=(value)
      @bgm_volume = [[value.to_i, 0].max, 100].min
      bgm_play(*@last_bgm) if @last_bgm
    end

    def sfx_volume=(value)
      @sfx_volume = [[value.to_i, 0].max, 100].min
      bgs_play(*@last_bgs) if @last_bgs
    end
  end
end

# ---------------------------------------------------------------------- Input
# mkxp-oneshot button names -> RGSS buttons (same keys/gamepad as on PC):
#   ACTION  Z/Space/Enter, CANCEL X/Esc, MENU A, ITEMS S, RUN Shift,
#   DEACTIVATE D, L Q, R W
module Input
  ACTION     = C
  CANCEL     = B
  MENU       = X
  ITEMS      = Y
  RUN        = A
  DEACTIVATE = Z

  # The Android in-game menu (☰ → Quit) asks the game to quit, like closing
  # the window on PC (OneShot then offers to save).
  def self.quit?
    Android.quit_requested?
  end
end

# --------------------------------------------------------------------- Marshal
# A save file cut short (app killed while saving) raises EOFError, which
# OneShot's loader does not rescue: it only expects TypeError/ArgumentError
# for corrupt saves and then restores save_backups/. Report it the same way.
module Marshal
  class << self
    alias_method :__oneshot_load, :load
    def load(source, *args, **kw)
      __oneshot_load(source, *args, **kw)
    rescue EOFError => e
      raise ArgumentError, "marshal data too short (#{e.message})"
    end
    alias_method :restore, :load
  end
end

# ------------------------------------------------------------------ misc
# Called by an event on an unused developer map ("store pan"); not defined
# anywhere in the shipped scripts. Harmless no-op so it can never crash.
def clamp_panorama
end unless defined?(clamp_panorama)
