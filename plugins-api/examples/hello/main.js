// Example "hello" plugin for KitsuGram.
kg.addMenuItem({
  title: "Hello plugin",
  onClick: () => {
    const n = Number(kg.storage.get("clicks") || "0") + 1;
    kg.storage.set("clicks", String(n));
    kg.toast("Hello from a plugin! Clicks: " + n);
  },
});

kg.on("message", (m) => {
  if (m.outgoing && m.text === "/hello") {
    kg.sendMessage(m.chatId, "Hello from KitsuGram plugin!");
  }
});
