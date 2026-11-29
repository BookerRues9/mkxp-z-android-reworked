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
    when "WritePrivateProfileString", "WritePrivateProfileStringA" then 1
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

  def self.ini_value(file, section, key)
    path = file.empty? ? "Game.ini" : file.sub(/^\.[\\\/]/, "")
    INI_CACHE[path] ||= begin
      h = {}
      cur = nil
      File.read(path).force_encoding("UTF-8").each_line do |l|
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
