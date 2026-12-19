// KitsuGram plugin runtime (API version 1). Shared by Android and Windows.
// Evaluated once per plugin sandbox before the plugin code. It builds the `kg` object from the granted permissions.
(function () {
  "use strict";
  var host = globalThis.__host;
  delete globalThis.__host; // plugins must not reach the host directly

  var state = {
    perms: {},
    messageListeners: [],
    menu: {},
    actions: {},
    fetches: {},
    nextId: 1,
  };

  function callHost(op, args) {
    var r = host(op, JSON.stringify(args));
    return r === undefined ? undefined : JSON.parse(r);
  }
  function need(p) {
    if (!state.perms[p]) throw new Error("permission denied: " + p);
  }
  function str(v, name, max) {
    if (typeof v !== "string") throw new TypeError(name + " must be a string");
    if (v.length > max) throw new RangeError(name + " is too long");
    return v;
  }
  function fn(v, name) {
    if (typeof v !== "function") throw new TypeError(name + " must be a function");
    return v;
  }
  function logError(where, e) {
    try {
      callHost("log", { text: where + ": " + String(e) + (e && e.stack ? "\n" + e.stack : "") });
    } catch (ignored) {}
  }

  var kg = {
    apiVersion: 1,

    on: function (event, cb) {
      need("messages.read");
      if (event !== "message") throw new Error("unknown event: " + event);
      state.messageListeners.push(fn(cb, "callback"));
    },

    sendMessage: function (chatId, text) {
      need("messages.send");
      if (typeof chatId !== "number" || !isFinite(chatId)) throw new TypeError("chatId must be a number");
      callHost("sendMessage", { chatId: chatId, text: str(text, "text", 4096) });
    },

    addMenuItem: function (item) {
      need("ui");
      if (!item || typeof item !== "object") throw new TypeError("item must be an object");
      var title = str(item.title, "title", 100);
      var id = state.nextId++;
      state.menu[id] = fn(item.onClick, "onClick");
      callHost("addMenuItem", { id: id, title: title });
    },

    addMessageAction: function (action) {
      need("ui");
      if (!action || typeof action !== "object") throw new TypeError("action must be an object");
      var title = str(action.title, "title", 100);
      var id = state.nextId++;
      state.actions[id] = fn(action.onClick, "onClick");
      callHost("addMessageAction", { id: id, title: title });
    },

    toast: function (text) {
      need("ui");
      callHost("toast", { text: str(text, "text", 500) });
    },

    storage: Object.freeze({
      get: function (key) {
        need("storage");
        var r = callHost("storage.get", { key: str(key, "key", 128) });
        return r === undefined ? null : r;
      },
      set: function (key, value) {
        need("storage");
        callHost("storage.set", { key: str(key, "key", 128), value: str(value, "value", 262144) });
      },
    }),

    http: Object.freeze({
      fetch: function (url, options) {
        need("network");
        options = options || {};
        return new Promise(function (resolve, reject) {
          var id = state.nextId++;
          state.fetches[id] = { resolve: resolve, reject: reject };
          try {
            callHost("http.fetch", {
              id: id,
              url: str(url, "url", 2048),
              method: options.method === undefined ? "GET" : str(options.method, "method", 10),
              headers: options.headers || {},
              body: options.body === undefined ? null : str(options.body, "body", 1048576),
            });
          } catch (e) {
            delete state.fetches[id];
            reject(e);
          }
        });
      },
    }),
  };

  globalThis.__kitsu_init = function (manifestJson) {
    var m = JSON.parse(manifestJson);
    (m.permissions || []).forEach(function (p) {
      state.perms[p] = true;
    });
    Object.defineProperty(globalThis, "kg", { value: Object.freeze(kg), writable: false, configurable: false });
    globalThis.console = {
      log: function () {
        callHost("log", { text: Array.prototype.map.call(arguments, String).join(" ") });
      },
    };
    delete globalThis.__kitsu_init;
  };

  // One entry point for events coming from the app. Argument: JSON {kind, id?, data?, error?}.
  globalThis.__kitsu_dispatch = function (json) {
    var ev = JSON.parse(json);
    switch (ev.kind) {
      case "message":
        var msg = Object.freeze(ev.data);
        state.messageListeners.slice().forEach(function (cb) {
          try {
            cb(msg);
          } catch (e) {
            logError("message listener", e);
          }
        });
        break;
      case "menu":
        if (state.menu[ev.id]) state.menu[ev.id]();
        break;
      case "action":
        if (state.actions[ev.id]) state.actions[ev.id](Object.freeze(ev.data));
        break;
      case "fetch":
        var p = state.fetches[ev.id];
        if (!p) break;
        delete state.fetches[ev.id];
        if (ev.error) {
          p.reject(new Error(ev.error));
        } else {
          var d = ev.data;
          p.resolve(
            Object.freeze({
              status: d.status,
              ok: d.status >= 200 && d.status < 300,
              headers: d.headers || {},
              text: function () {
                return d.body;
              },
              json: function () {
                return JSON.parse(d.body);
              },
            })
          );
        }
        break;
      default:
        throw new Error("unknown event kind: " + ev.kind);
    }
  };
})();
