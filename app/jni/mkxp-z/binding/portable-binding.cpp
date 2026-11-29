/*
 * portable-binding.cpp
 *
 * The "Android" Ruby module for the platforms without the Java launcher,
 * so the scripts written for the Android app (OneShot layer, patches)
 * run unchanged on iOS and Linux. Android.bridge goes to
 * Portable::bridge() instead of Java.
 */

#include "binding-util.h"
#include "sharedstate.h"
#include "eventthread.h"
#include "portable/platform.h"

#include <SDL.h>
#include <zlib.h>
#include <ruby/thread.h>

#include <string>

struct PortableCall
{
	std::string cmd, arg, result;
};

static void *portableCallNoGVL(void *data)
{
	PortableCall *c = static_cast<PortableCall *>(data);
	c->result = Portable::bridge(c->cmd, c->arg);
	return 0;
}

RB_METHOD(portableBridge)
{
	RB_UNUSED_PARAM;

	VALUE cmd, arg = Qnil;
	rb_scan_args(argc, argv, "11", &cmd, &arg);

	PortableCall call;
	cmd = rb_obj_as_string(cmd);
	call.cmd = std::string(RSTRING_PTR(cmd), RSTRING_LEN(cmd));
	if (!NIL_P(arg)) {
		arg = rb_obj_as_string(arg);
		call.arg = std::string(RSTRING_PTR(arg), RSTRING_LEN(arg));
	}

	rb_thread_call_without_gvl(portableCallNoGVL, &call, NULL, NULL);

	return rb_utf8_str_new(call.result.data(), (long)call.result.size());
}

RB_METHOD(portableCrc32)
{
	RB_UNUSED_PARAM;

	VALUE str;
	rb_scan_args(argc, argv, "1", &str);
	str = rb_obj_as_string(str);

	uLong crc = crc32(0L, Z_NULL, 0);
	crc = crc32(crc, reinterpret_cast<const Bytef *>(RSTRING_PTR(str)), (uInt)RSTRING_LEN(str));

	return ULONG2NUM((unsigned long)crc);
}

RB_METHOD(portableFalse)
{
	RB_UNUSED_PARAM;
	return Qfalse;
}

RB_METHOD(portableNil)
{
	RB_UNUSED_PARAM;
	return Qnil;
}

RB_METHOD(portableDevice)
{
	RB_UNUSED_PARAM;
#if defined(__IPHONEOS__)
	return rb_str_new_cstr("iOS");
#else
	return rb_str_new_cstr(SDL_GetPlatform());
#endif
}

RB_METHOD(portableTouches)
{
	RB_UNUSED_PARAM;

	VALUE ary = rb_ary_new();
	RGSSThreadData &rtData = shState->rtData();

	for (int i = 0; i < MAX_FINGERS; i++) {
		const EventThread::FingerState &f = EventThread::touchState.fingers[i];
		if (!f.down)
			continue;

		int x = (int)((f.x - rtData.screenOffset.x) * rtData.sizeResoRatio.x);
		int y = (int)((f.y - rtData.screenOffset.y) * rtData.sizeResoRatio.y);

		VALUE pt = rb_ary_new2(2);
		rb_ary_push(pt, INT2NUM(x));
		rb_ary_push(pt, INT2NUM(y));
		rb_ary_push(ary, pt);
	}

	return ary;
}

static VALUE requireZlib(VALUE)
{
	return rb_require("zlib");
}

void portableBindingInit()
{
	/* RGSS has Zlib built in (the extension is linked in statically). */
	int state = 0;
	rb_protect(requireZlib, Qnil, &state);
	if (state)
		rb_set_errinfo(Qnil);

	VALUE module = rb_define_module("Android");

	rb_const_set(module, rb_intern("SDK_VERSION"), INT2NUM(0));
	rb_const_set(module, rb_intern("PORTABLE"), Qtrue);
	rb_const_set(module, rb_intern("PLATFORM"), rb_str_new_cstr(SDL_GetPlatform()));

	_rb_define_module_function(module, "device", portableDevice);
	_rb_define_module_function(module, "is_tablet?", portableFalse);
	_rb_define_module_function(module, "is_tv?", portableFalse);
	_rb_define_module_function(module, "is_chromebook?", portableFalse);
	_rb_define_module_function(module, "is_dex_mode?", portableFalse);
	_rb_define_module_function(module, "has_vibrator?", portableFalse);
	_rb_define_module_function(module, "vibrate", portableNil);
	_rb_define_module_function(module, "vibrate_stop", portableNil);
	_rb_define_module_function(module, "in_multiwindow?", portableFalse);
	_rb_define_module_function(module, "bridge", portableBridge);
	_rb_define_module_function(module, "crc32", portableCrc32);
	_rb_define_module_function(module, "quit_requested?", portableFalse);
	_rb_define_module_function(module, "touches", portableTouches);
}
