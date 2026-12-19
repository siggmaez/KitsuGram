#include "kitsu_js.h"

#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "../quickjs/quickjs.h"

#ifdef _WIN32
#include <windows.h>
static int64_t now_ms(void) { return (int64_t)GetTickCount64(); }
#else
#include <time.h>
static int64_t now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}
#endif

struct KitsuJs {
    JSRuntime *rt;
    JSContext *ctx;
    KitsuHostFn host;
    void *user;
    int64_t deadline; /* 0 = none */
    int timed_out;
};

static char *dup_str(const char *s) {
    size_t n = strlen(s);
    char *r = (char *)malloc(n + 1);
    if (r) memcpy(r, s, n + 1);
    return r;
}

void kitsu_free(void *ptr) { free(ptr); }

static int interrupt_cb(JSContext *ctx, void *opaque) {
    KitsuJs *js = (KitsuJs *)opaque;
    (void)ctx;
    if (js->deadline && now_ms() > js->deadline) {
        js->timed_out = 1;
        return 1;
    }
    return 0;
}

static JSValue js_host(JSContext *ctx, JSValueConst this_val, int argc, JSValueConst *argv) {
    KitsuJs *js = (KitsuJs *)JS_GetContextOpaque(ctx);
    const char *op, *args = NULL;
    char *res;
    JSValue ret;
    (void)this_val;
    if (argc < 1) return JS_ThrowTypeError(ctx, "host: op required");
    op = JS_ToCString(ctx, argv[0]);
    if (!op) return JS_EXCEPTION;
    if (argc > 1 && !JS_IsUndefined(argv[1])) {
        args = JS_ToCString(ctx, argv[1]);
        if (!args) {
            JS_FreeCString(ctx, op);
            return JS_EXCEPTION;
        }
    }
    res = js->host ? js->host(js->user, op, args ? args : "") : NULL;
    JS_FreeCString(ctx, op);
    if (args) JS_FreeCString(ctx, args);
    if (!res) return JS_UNDEFINED;
    if (res[0] == 'E' && res[1] == ':') {
        ret = JS_ThrowPlainError(ctx, "%s", res + 2); /* InternalError is uncatchable in quickjs-ng */
    } else if (res[0] == 'R' && res[1] == ':') {
        ret = JS_NewString(ctx, res + 2);
    } else {
        ret = JS_UNDEFINED;
    }
    free(res);
    return ret;
}

KitsuJs *kitsu_js_new(size_t memory_limit, size_t stack_size, KitsuHostFn host, void *user) {
    KitsuJs *js = (KitsuJs *)calloc(1, sizeof(KitsuJs));
    JSValue global, fn;
    if (!js) return NULL;
    js->host = host;
    js->user = user;
    js->rt = JS_NewRuntime();
    if (!js->rt) {
        free(js);
        return NULL;
    }
    if (memory_limit) JS_SetMemoryLimit(js->rt, memory_limit);
    if (stack_size) JS_SetMaxStackSize(js->rt, stack_size);
    JS_SetInterruptHandler(js->rt, interrupt_cb, js);
    js->ctx = JS_NewContext(js->rt);
    if (!js->ctx) {
        JS_FreeRuntime(js->rt);
        free(js);
        return NULL;
    }
    JS_SetContextOpaque(js->ctx, js);
    global = JS_GetGlobalObject(js->ctx);
    fn = JS_NewCFunction(js->ctx, js_host, "__host", 2);
    JS_SetPropertyStr(js->ctx, global, "__host", fn);
    JS_FreeValue(js->ctx, global);
    return js;
}

void kitsu_js_free(KitsuJs *js) {
    if (!js) return;
    JS_FreeContext(js->ctx);
    JS_FreeRuntime(js->rt);
    free(js);
}

static char *exception_text(KitsuJs *js, JSContext *ctx) {
    JSValue ex = JS_GetException(ctx);
    const char *msg = JS_ToCString(ctx, ex);
    JSValue stack = JS_UNDEFINED;
    const char *st = NULL;
    char *out;
    size_t n;
    if (js->timed_out) {
        JS_FreeCString(ctx, msg);
        JS_FreeValue(ctx, ex);
        return dup_str("timeout: script ran too long");
    }
    if (JS_IsObject(ex)) {
        stack = JS_GetPropertyStr(ctx, ex, "stack");
        if (!JS_IsUndefined(stack)) st = JS_ToCString(ctx, stack);
    }
    n = (msg ? strlen(msg) : 0) + (st ? strlen(st) : 0) + 4;
    out = (char *)malloc(n);
    if (out) snprintf(out, n, "%s%s%s", msg ? msg : "error", st ? "\n" : "", st ? st : "");
    if (msg) JS_FreeCString(ctx, msg);
    if (st) JS_FreeCString(ctx, st);
    JS_FreeValue(ctx, stack);
    JS_FreeValue(ctx, ex);
    return out;
}

static char *value_to_string(JSContext *ctx, JSValueConst v) {
    const char *s;
    char *out;
    if (JS_IsUndefined(v) || JS_IsNull(v)) return dup_str("");
    s = JS_ToCString(ctx, v);
    if (!s) return dup_str("");
    out = dup_str(s);
    JS_FreeCString(ctx, s);
    return out;
}

/* Runs pending promise jobs. Returns 0 or -1 (with *err). */
static int pump_jobs(KitsuJs *js, char **err) {
    for (;;) {
        JSContext *c = NULL;
        int r = JS_ExecutePendingJob(js->rt, &c);
        if (r == 0) return 0;
        if (r < 0) {
            *err = exception_text(js, c ? c : js->ctx);
            return -1;
        }
    }
}

static char *finish(KitsuJs *js, JSValue v, char **err) {
    char *out = NULL;
    if (JS_IsException(v)) {
        *err = exception_text(js, js->ctx);
    } else {
        out = value_to_string(js->ctx, v);
        JS_FreeValue(js->ctx, v);
        if (pump_jobs(js, err) != 0) {
            free(out);
            out = NULL;
        }
    }
    js->deadline = 0;
    return out;
}

static void begin(KitsuJs *js, int timeout_ms) {
    js->timed_out = 0;
    js->deadline = timeout_ms > 0 ? now_ms() + timeout_ms : 0;
}

char *kitsu_js_eval(KitsuJs *js, const char *code, const char *filename, int timeout_ms, char **err) {
    JSValue v;
    *err = NULL;
    begin(js, timeout_ms);
    v = JS_Eval(js->ctx, code, strlen(code), filename ? filename : "<eval>", JS_EVAL_TYPE_GLOBAL);
    return finish(js, v, err);
}

char *kitsu_js_call(KitsuJs *js, const char *fn, const char *arg, int timeout_ms, char **err) {
    JSValue global, f, a, v;
    *err = NULL;
    begin(js, timeout_ms);
    global = JS_GetGlobalObject(js->ctx);
    f = JS_GetPropertyStr(js->ctx, global, fn);
    JS_FreeValue(js->ctx, global);
    if (!JS_IsFunction(js->ctx, f)) {
        JS_FreeValue(js->ctx, f);
        js->deadline = 0;
        *err = dup_str("function not found");
        return NULL;
    }
    a = JS_NewString(js->ctx, arg ? arg : "");
    v = JS_Call(js->ctx, f, JS_UNDEFINED, 1, &a);
    JS_FreeValue(js->ctx, a);
    JS_FreeValue(js->ctx, f);
    return finish(js, v, err);
}
