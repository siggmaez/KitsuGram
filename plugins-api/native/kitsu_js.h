/*
 * KitsuGram plugin engine core: a sandboxed QuickJS runtime (quickjs-ng) with
 *  - a memory limit and a stack limit,
 *  - a per-call time limit (interrupt handler),
 *  - no OS access (quickjs-libc is not linked), the only way out is one host function.
 * Shared by Android (JNI) and Windows (C++). MIT/GPL compatible, see docs/PLUGINS.md.
 */
#ifndef KITSU_JS_H
#define KITSU_JS_H

#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct KitsuJs KitsuJs;

/*
 * Host callback, called from JS through the hidden global __host(op, argsJson).
 * Returns a malloc'ed string (freed by the engine):
 *   NULL        -> JS gets undefined
 *   "R:<json>"  -> JS gets the string <json>
 *   "E:<text>"  -> JS gets a thrown Error(<text>)
 */
typedef char *(*KitsuHostFn)(void *user, const char *op, const char *args_json);

KitsuJs *kitsu_js_new(size_t memory_limit, size_t stack_size, KitsuHostFn host, void *user);
void kitsu_js_free(KitsuJs *js);

/* Evaluates global code. Returns a malloc'ed string with the result ("" for undefined),
 * or NULL on error with *err set to a malloc'ed message. timeout_ms <= 0: no limit. */
char *kitsu_js_eval(KitsuJs *js, const char *code, const char *filename, int timeout_ms, char **err);

/* Calls global function `fn` with one string argument. Same result convention. */
char *kitsu_js_call(KitsuJs *js, const char *fn, const char *arg, int timeout_ms, char **err);

void kitsu_free(void *ptr);

#ifdef __cplusplus
}
#endif

#endif
