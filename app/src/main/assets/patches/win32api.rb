# encoding: utf-8
# mkxp-z Android compatibility patch: Win32API
# PC games call Windows DLL functions through Win32API. Those don't exist on
# Android, so this stub answers the common ones and returns 0 for the rest.
class Win32API
  INI_CACHE = {}

  def initialize(dll, func, *_args)
    @dll = dll.to_s.downcase
    @func = func.to_s
  end

  def call(*a)
    case @func
    when "GetPrivateProfileString", "GetPrivateProfileStringA", "GetPrivateProfileStringW"
      section, key, default, buf, size, file = a
      val = Win32API.ini_value(file.to_s, section.to_s, key.to_s) || default.to_s
      if buf.is_a?(String)
        s = val.byteslice(0, [size.to_i - 1, 0].max)
        buf[0, s.bytesize] = s
        buf[s.bytesize] = "\0" if buf.bytesize > s.bytesize
        s.bytesize
      else
        val.bytesize
      end
    when "GetPrivateProfileInt", "GetPrivateProfileIntA", "GetPrivateProfileIntW"
      section, key, default, file = a
      val = Win32API.ini_value(file.to_s, section.to_s, key.to_s)
      val.nil? ? default.to_i : val.to_i
    when "WritePrivateProfileString", "WritePrivateProfileStringA", "WritePrivateProfileStringW"
      section, key, value, file = a
      Win32API.ini_write(file.to_s, section, key, value) ? 1 : 0
    when "GetAsyncKeyState", "GetKeyState" then 0
    when "GetKeyboardState" then 1
    when "FindWindow", "FindWindowA", "FindWindowEx", "GetActiveWindow", "GetForegroundWindow", "GetDesktopWindow" then 1
    when "GetSystemMetrics"
      case a[0].to_i
      when 0 then Graphics.width
      when 1 then Graphics.height
      else 0
      end
    when "GetCursorPos", "ScreenToClient"
      buf = a.find { |x| x.is_a?(String) }
      if buf && buf.bytesize >= 8
        mx = (Input.mouse_x rescue 0).to_i
        my = (Input.mouse_y rescue 0).to_i
        buf[0, 8] = [mx, my].pack("ll")
      end
      1
    when "ShowCursor" then 0
    when "MessageBox", "MessageBoxA", "MessageBoxW"
      print(a[1].to_s) rescue nil
      1
    when "GetTickCount", "timeGetTime" then (Time.now.to_f * 1000).to_i & 0x7fffffff
    when "Sleep" then sleep(a[0].to_i / 1000.0) rescue 0; 0
    when "GetUserName", "GetUserNameA"
      buf = a[0]
      name = (System.user_name rescue "Player").to_s
      buf[0, name.bytesize] = name if buf.is_a?(String) && buf.bytesize > name.bytesize
      1
    else
      0
    end
  end
  alias Call call

  def self.ini_path(file)
    file.empty? ? "Game.ini" : file.sub(/^\.[\\\/]/, "")
  end

  # Writes key=value under [section], preserving the rest of the file.
  # nil key removes the section, nil value removes the key.
  def self.ini_write(file, section, key, value)
    path = ini_path(file)
    sec = section.to_s.encode("UTF-8").b
    return false if sec.empty?
    key_b = key.nil? ? nil : key.to_s.encode("UTF-8").b
    lines = File.exist?(path) ? File.binread(path).split(/(?<=\n)/) : []
    sec_rx = /\A\s*\[\s*#{Regexp.escape(sec)}\s*\]\s*\z/i
    key_rx = key_b && /\A\s*#{Regexp.escape(key_b)}\s*=/
    head = lines.index { |l| l =~ sec_rx }
    stop = head
    if head
      stop = head + 1
      stop += 1 while stop < lines.size && lines[stop] !~ /\A\s*\[/
    end
    if key_b.nil?
      return true if head.nil?
      lines.slice!(head...stop)
    elsif value.nil?
      if head
        cut = (head + 1...stop).find { |i| lines[i] =~ key_rx }
        lines.delete_at(cut) if cut
      end
    else
      entry = key_b + "=".b + value.to_s.b
      hit = head && (head + 1...stop).find { |i| lines[i] =~ key_rx }
      if hit
        eol = lines[hit][/\r?\n\z/] || "\n"
        lines[hit] = entry + eol
      elsif head
        lines[stop - 1] += "\n" if stop > head && lines[stop - 1] !~ /\n\z/
        lines.insert(stop, entry + "\n")
      else
        lines << "\n" unless lines.empty? || lines.last.end_with?("\n")
        lines << "[".b + sec + "]".b + "\n"
        lines << entry + "\n"
      end
    end
    File.binwrite(path, lines.join)
    INI_CACHE.delete(path)
    true
  rescue StandardError
    false
  end

  def self.ini_value(file, section, key)
    path = ini_path(file)
    INI_CACHE[path] ||= begin
      h = {}
      cur = nil
      # INI files carry cp932 titles (invalid UTF-8): a UTF-8 regex raises
      # ArgumentError and the rescue below would silently return every default.
      File.binread(path).force_encoding("ASCII-8BIT").each_line do |l|
        l = l.strip
        if l =~ /^\[(.+)\]$/ then cur = $1.downcase
        elsif cur && l.include?("=")
          k, v = l.split("=", 2)
          (h[cur] ||= {})[k.strip.downcase] = v.strip
        end
      end
      h
    rescue StandardError
      {}
    end
    (INI_CACHE[path][section.downcase] || {})[key.downcase]
  end
end
