#include "binding-util.h"
#include "sharedstate.h"
#include "eventthread.h"

#include <SDL.h>
#include <jni.h>
#include <zlib.h>
#include <ruby/thread.h>

#include <atomic>
#include <string>
#include <vector>

/* ------------------------------------------------------------------------
 * Java <-> Ruby bridge
 *
 * Android.bridge(cmd, arg) -> String
 *   Calls the static Java method MainActivity.bridge(String, byte[]) -> byte[]
 *   with the Ruby GVL released, so blocking calls (dialogs, text input)
 *   never freeze other Ruby threads (OneShot calls msgbox from a Thread
 *   while the main thread keeps calling Graphics.update).
 * ---------------------------------------------------------------------- */

static std::atomic<bool> g_quitRequested(false);

extern "C" JNIEXPORT void JNICALL
Java_com_hatkid_mkxpz_MainActivity_nativeRequestQuit(JNIEnv *, jclass)
{
	g_quitRequested = true;
}

struct BridgeCall
{
	std::string cmd;
	std::string arg;
	std::string result;
};

static void *bridgeCallNoGVL(void *data)
{
	BridgeCall *call = static_cast<BridgeCall *>(data);

	JNIEnv *env = (JNIEnv *)SDL_AndroidGetJNIEnv();
	if (!env)
		return 0;

	jobject activity = (jobject)SDL_AndroidGetActivity();
	if (!activity)
		return 0;

	jclass cls = env->GetObjectClass(activity);
	jmethodID mID = env->GetStaticMethodID(cls, "bridge", "(Ljava/lang/String;[B)[B");

	if (mID) {
		jstring jcmd = env->NewStringUTF(call->cmd.c_str());
		jbyteArray jarg = env->NewByteArray((jsize)call->arg.size());
		if (!call->arg.empty())
			env->SetByteArrayRegion(jarg, 0, (jsize)call->arg.size(),
			                        reinterpret_cast<const jbyte *>(call->arg.data()));

		jbyteArray jres = (jbyteArray)env->CallStaticObjectMethod(cls, mID, jcmd, jarg);

		if (env->ExceptionCheck()) {
			env->ExceptionDescribe();
			env->ExceptionClear();
			jres = 0;
		}

		if (jres) {
			jsize len = env->GetArrayLength(jres);
			if (len > 0) {
				call->result.resize((size_t)len);
				env->GetByteArrayRegion(jres, 0, len, reinterpret_cast<jbyte *>(&call->result[0]));
			}
			env->DeleteLocalRef(jres);
		}

		env->DeleteLocalRef(jarg);
		env->DeleteLocalRef(jcmd);
	} else if (env->ExceptionCheck()) {
		env->ExceptionClear();
	}

	env->DeleteLocalRef(cls);
	env->DeleteLocalRef(activity);

	return 0;
}

RB_METHOD(androidBridge)
{
	RB_UNUSED_PARAM;

	VALUE cmd, arg = Qnil;
	rb_scan_args(argc, argv, "11", &cmd, &arg);

	BridgeCall call;
	cmd = rb_obj_as_string(cmd);
	call.cmd = std::string(RSTRING_PTR(cmd), RSTRING_LEN(cmd));
	if (!NIL_P(arg)) {
		arg = rb_obj_as_string(arg);
		call.arg = std::string(RSTRING_PTR(arg), RSTRING_LEN(arg));
	}

	rb_thread_call_without_gvl(bridgeCallNoGVL, &call, NULL, NULL);

	return rb_utf8_str_new(call.result.data(), (long)call.result.size());
}

/* Android.crc32(str) -> Integer (same value as Zlib.crc32) */
RB_METHOD(androidCrc32)
{
	RB_UNUSED_PARAM;

	VALUE str;
	rb_scan_args(argc, argv, "1", &str);
	str = rb_obj_as_string(str);

	uLong crc = crc32(0L, Z_NULL, 0);
	crc = crc32(crc, reinterpret_cast<const Bytef *>(RSTRING_PTR(str)), (uInt)RSTRING_LEN(str));

	return ULONG2NUM((unsigned long)crc);
}

/* Android.quit_requested? -> true once after the player picked
 * "Quit" in the Android in-game menu (consumes the request). */
RB_METHOD(androidQuitRequested)
{
	RB_UNUSED_PARAM;

	return rb_bool_new(g_quitRequested.exchange(false));
}

/* Android.touches -> [[x, y], ...] fingers currently on the screen,
 * converted to game (Graphics) coordinates. */
RB_METHOD(androidTouches)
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

RB_METHOD(androidDeviceInfo)
{
	RB_UNUSED_PARAM;

	VALUE hash = rb_hash_new();
	JNIEnv *env = (JNIEnv *)SDL_AndroidGetJNIEnv();
	jclass cls = env->FindClass("android/os/Build");

	// Build.BRAND field
	jfieldID fIDBrand = env->GetStaticFieldID(cls, "BRAND", "Ljava/lang/String;");
	jstring strJBrand = (jstring)env->GetStaticObjectField(cls, fIDBrand);
	const char *strCBrand = env->GetStringUTFChars(strJBrand, 0);

	// Build.MANUFACTURER field
	jfieldID fIDManufacturer = env->GetStaticFieldID(cls, "MANUFACTURER", "Ljava/lang/String;");
	jstring strJManufacturer = (jstring)env->GetStaticObjectField(cls, fIDManufacturer);
	const char *strCManufacturer = env->GetStringUTFChars(strJManufacturer, 0);

	// Build.MODEL field
	jfieldID fIDModel = env->GetStaticFieldID(cls, "MODEL", "Ljava/lang/String;");
	jstring strJModel = (jstring)env->GetStaticObjectField(cls, fIDModel);
	const char *strCModel = env->GetStringUTFChars(strJModel, 0);

	// Build.PRODUCT field
	jfieldID fIDProduct = env->GetStaticFieldID(cls, "PRODUCT", "Ljava/lang/String;");
	jstring strJProduct = (jstring)env->GetStaticObjectField(cls, fIDProduct);
	const char *strCProduct = env->GetStringUTFChars(strJProduct, 0);

	rb_hash_aset(hash, ID2SYM(rb_intern("brand")), rb_str_new_cstr(strCBrand));
	rb_hash_aset(hash, ID2SYM(rb_intern("manufacturer")), rb_str_new_cstr(strCManufacturer));
	rb_hash_aset(hash, ID2SYM(rb_intern("model")), rb_str_new_cstr(strCModel));
	rb_hash_aset(hash, ID2SYM(rb_intern("product")), rb_str_new_cstr(strCProduct));

	env->ReleaseStringUTFChars(strJBrand, strCBrand);
	env->ReleaseStringUTFChars(strJManufacturer, strCManufacturer);
	env->ReleaseStringUTFChars(strJModel, strCModel);
	env->ReleaseStringUTFChars(strJProduct, strCProduct);
	env->DeleteLocalRef(strJBrand);
	env->DeleteLocalRef(strJManufacturer);
	env->DeleteLocalRef(strJModel);
	env->DeleteLocalRef(strJProduct);
	env->DeleteLocalRef(cls);

	return hash;
}

RB_METHOD(androidIsTablet)
{
	RB_UNUSED_PARAM;

	return rb_bool_new(SDL_IsTablet() == SDL_TRUE);
}

RB_METHOD(androidIsTV)
{
	RB_UNUSED_PARAM;

	return rb_bool_new(SDL_IsAndroidTV() == SDL_TRUE);
}

RB_METHOD(androidIsChromebook)
{
	RB_UNUSED_PARAM;

	return rb_bool_new(SDL_IsChromebook() == SDL_TRUE);
}

RB_METHOD(androidIsDeXMode)
{
	RB_UNUSED_PARAM;

	return rb_bool_new(SDL_IsDeXMode() == SDL_TRUE);
}

RB_METHOD(androidHasVibrator)
{
	RB_UNUSED_PARAM;

	JNIEnv *env = (JNIEnv *)SDL_AndroidGetJNIEnv();
	jobject activity = (jobject)SDL_AndroidGetActivity();
	jclass cls = env->GetObjectClass(activity);

	jmethodID mID = env->GetStaticMethodID(cls, "hasVibrator", "()Z");
	SDL_assert(mID != 0);
	jboolean hasVibrator = (jboolean)env->CallStaticBooleanMethod(cls, mID);

	env->DeleteLocalRef(cls);
	env->DeleteLocalRef(activity);

	return rb_bool_new(hasVibrator);
}

RB_METHOD(androidVibrate)
{
	RB_UNUSED_PARAM;

	int duration;
	rb_get_args(argc, argv, "i", &duration RB_ARG_END);

	JNIEnv *env = (JNIEnv *)SDL_AndroidGetJNIEnv();
	jobject activity = (jobject)SDL_AndroidGetActivity();
	jclass cls = env->GetObjectClass(activity);

	jmethodID mID = env->GetStaticMethodID(cls, "vibrate", "(I)V");
	SDL_assert(mID != 0);
	env->CallStaticVoidMethod(cls, mID, (jint)duration);

	env->DeleteLocalRef(cls);
	env->DeleteLocalRef(activity);

	return Qnil;
}

RB_METHOD(androidVibrateStop)
{
	RB_UNUSED_PARAM;

	JNIEnv *env = (JNIEnv *)SDL_AndroidGetJNIEnv();
	jobject activity = (jobject)SDL_AndroidGetActivity();
	jclass cls = env->GetObjectClass(activity);

	jmethodID mID = env->GetStaticMethodID(cls, "vibrateStop", "()V");
	SDL_assert(mID != 0);
	env->CallStaticVoidMethod(cls, mID);

	env->DeleteLocalRef(cls);
	env->DeleteLocalRef(activity);

	return Qnil;
}

RB_METHOD(androidInMultiWindow)
{
	RB_UNUSED_PARAM;

	JNIEnv *env = (JNIEnv *)SDL_AndroidGetJNIEnv();
	jobject activity = (jobject)SDL_AndroidGetActivity();
	jclass cls = env->GetObjectClass(activity);

	jmethodID mID = env->GetStaticMethodID(cls, "inMultiWindow", "(Landroid/app/Activity;)Z");
	SDL_assert(mID != 0);
	jboolean winMode = (jboolean)env->CallStaticBooleanMethod(cls, mID, activity);

	env->DeleteLocalRef(cls);
	env->DeleteLocalRef(activity);

	return rb_bool_new(winMode);
}

static VALUE androidRequireZlib(VALUE)
{
	return rb_require("zlib");
}

void androidBindingInit()
{
	/* RGSS has Zlib built in (linked into libruby as a static extension) */
	int zstate = 0;
	rb_protect(androidRequireZlib, Qnil, &zstate);
	if (zstate)
		rb_set_errinfo(Qnil);

	VALUE module = rb_define_module("Android");

	// Android version/device info
	rb_const_set(module, rb_intern("SDK_VERSION"), INT2NUM(SDL_GetAndroidSDKVersion()));
	_rb_define_module_function(module, "device", androidDeviceInfo);
	_rb_define_module_function(module, "is_tablet?", androidIsTablet);
	_rb_define_module_function(module, "is_tv?", androidIsTV);
	_rb_define_module_function(module, "is_chromebook?", androidIsChromebook);
	_rb_define_module_function(module, "is_dex_mode?", androidIsDeXMode);

	// Vibration
	_rb_define_module_function(module, "has_vibrator?", androidHasVibrator);
	_rb_define_module_function(module, "vibrate", androidVibrate);
	_rb_define_module_function(module, "vibrate_stop", androidVibrateStop);

	// Multi-window (Android 7.0+)
	_rb_define_module_function(module, "in_multiwindow?", androidInMultiWindow);

	// Generic Java bridge (used by the OneShot compatibility layer)
	_rb_define_module_function(module, "bridge", androidBridge);
	_rb_define_module_function(module, "crc32", androidCrc32);
	_rb_define_module_function(module, "quit_requested?", androidQuitRequested);
	_rb_define_module_function(module, "touches", androidTouches);
}