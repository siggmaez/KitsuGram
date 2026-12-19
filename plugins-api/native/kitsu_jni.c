/* JNI glue for app.kitsugram.plugins.JsEngine (Android and host-side unit tests). All strings travel as UTF-8 byte[]. */
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>

#include "kitsu_js.h"

typedef struct {
    KitsuJs *js;
    jobject engine; /* global ref to the JsEngine instance */
    jmethodID host_mid;
    JNIEnv *env; /* valid only during a native call */
    char *last_error;
} JniCtx;

static char *host_cb(void *user, const char *op, const char *args) {
    JniCtx *c = (JniCtx *)user;
    JNIEnv *env = c->env;
    jbyteArray jop, jargs, res;
    jsize n;
    char *out;
    if (!env) return NULL;
    jop = (*env)->NewByteArray(env, (jsize)strlen(op));
    (*env)->SetByteArrayRegion(env, jop, 0, (jsize)strlen(op), (const jbyte *)op);
    jargs = (*env)->NewByteArray(env, (jsize)strlen(args));
    (*env)->SetByteArrayRegion(env, jargs, 0, (jsize)strlen(args), (const jbyte *)args);
    res = (jbyteArray)(*env)->CallObjectMethod(env, c->engine, c->host_mid, jop, jargs);
    (*env)->DeleteLocalRef(env, jop);
    (*env)->DeleteLocalRef(env, jargs);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        out = (char *)malloc(16);
        if (out) strcpy(out, "E:host failure");
        return out;
    }
    if (!res) return NULL;
    n = (*env)->GetArrayLength(env, res);
    out = (char *)malloc((size_t)n + 1);
    if (out) {
        (*env)->GetByteArrayRegion(env, res, 0, n, (jbyte *)out);
        out[n] = 0;
    }
    (*env)->DeleteLocalRef(env, res);
    return out;
}

static char *to_cstr(JNIEnv *env, jbyteArray a) {
    jsize n;
    char *s;
    if (!a) return NULL;
    n = (*env)->GetArrayLength(env, a);
    s = (char *)malloc((size_t)n + 1);
    if (!s) return NULL;
    (*env)->GetByteArrayRegion(env, a, 0, n, (jbyte *)s);
    s[n] = 0;
    return s;
}

static jbyteArray to_jbytes(JNIEnv *env, const char *s) {
    jsize n = (jsize)strlen(s);
    jbyteArray a = (*env)->NewByteArray(env, n);
    (*env)->SetByteArrayRegion(env, a, 0, n, (const jbyte *)s);
    return a;
}

JNIEXPORT jlong JNICALL Java_app_kitsugram_plugins_JsEngine_nativeCreate(JNIEnv *env, jobject thiz, jlong mem, jint stack) {
    JniCtx *c = (JniCtx *)calloc(1, sizeof(JniCtx));
    jclass cls;
    if (!c) return 0;
    cls = (*env)->GetObjectClass(env, thiz);
    c->host_mid = (*env)->GetMethodID(env, cls, "hostCall", "([B[B)[B");
    if (!c->host_mid) {
        free(c);
        return 0;
    }
    c->engine = (*env)->NewGlobalRef(env, thiz);
    c->js = kitsu_js_new((size_t)mem, (size_t)stack, host_cb, c);
    if (!c->js) {
        (*env)->DeleteGlobalRef(env, c->engine);
        free(c);
        return 0;
    }
    return (jlong)(intptr_t)c;
}

JNIEXPORT void JNICALL Java_app_kitsugram_plugins_JsEngine_nativeDestroy(JNIEnv *env, jobject thiz, jlong handle) {
    JniCtx *c = (JniCtx *)(intptr_t)handle;
    (void)thiz;
    if (!c) return;
    c->env = env;
    kitsu_js_free(c->js);
    c->env = NULL;
    (*env)->DeleteGlobalRef(env, c->engine);
    free(c->last_error);
    free(c);
}

static jbyteArray finish_call(JNIEnv *env, JniCtx *c, char *res, char *err) {
    jbyteArray out = NULL;
    c->env = NULL;
    free(c->last_error);
    c->last_error = err;
    if (res) {
        out = to_jbytes(env, res);
        kitsu_free(res);
    }
    return out;
}

JNIEXPORT jbyteArray JNICALL Java_app_kitsugram_plugins_JsEngine_nativeEval(JNIEnv *env, jobject thiz, jlong handle, jbyteArray code, jbyteArray name, jint timeout) {
    JniCtx *c = (JniCtx *)(intptr_t)handle;
    char *scode = to_cstr(env, code), *sname = to_cstr(env, name), *err = NULL, *res;
    (void)thiz;
    c->env = env;
    res = kitsu_js_eval(c->js, scode ? scode : "", sname, (int)timeout, &err);
    free(scode);
    free(sname);
    return finish_call(env, c, res, err);
}

JNIEXPORT jbyteArray JNICALL Java_app_kitsugram_plugins_JsEngine_nativeCall(JNIEnv *env, jobject thiz, jlong handle, jbyteArray fn, jbyteArray arg, jint timeout) {
    JniCtx *c = (JniCtx *)(intptr_t)handle;
    char *sfn = to_cstr(env, fn), *sarg = to_cstr(env, arg), *err = NULL, *res;
    (void)thiz;
    c->env = env;
    res = kitsu_js_call(c->js, sfn ? sfn : "", sarg, (int)timeout, &err);
    free(sfn);
    free(sarg);
    return finish_call(env, c, res, err);
}

JNIEXPORT jbyteArray JNICALL Java_app_kitsugram_plugins_JsEngine_nativeLastError(JNIEnv *env, jobject thiz, jlong handle) {
    JniCtx *c = (JniCtx *)(intptr_t)handle;
    (void)thiz;
    return to_jbytes(env, c->last_error ? c->last_error : "");
}
