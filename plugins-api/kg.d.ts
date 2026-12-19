// KitsuGram plugin API, version 1. The global `kg` object is injected into the QuickJS sandbox.
// Every member needs the permission noted in its comment; without it the member is undefined / throws.

interface KgMessage {
  id: number;
  chatId: number;
  senderId: number;
  text: string;
  outgoing: boolean;
  date: number; // unix seconds
}

interface KgMenuItem { title: string; onClick: () => void }
interface KgMessageAction { title: string; onClick: (message: KgMessage) => void }

interface KgFetchOptions {
  method?: "GET" | "POST" | "PUT" | "DELETE";
  headers?: Record<string, string>;
  body?: string;
}
interface KgFetchResponse { status: number; ok: boolean; headers: Record<string, string>; text(): string; json(): any }

declare const kg: {
  /** permission: messages.read. Events: "message" (new incoming/outgoing message). */
  on(event: "message", cb: (message: KgMessage) => void): void;
  /** permission: messages.send */
  sendMessage(chatId: number, text: string): void;
  /** permission: ui */
  addMenuItem(item: KgMenuItem): void;
  /** permission: ui */
  addMessageAction(action: KgMessageAction): void;
  /** permission: ui */
  toast(text: string): void;
  /** permission: storage. Per-plugin key/value store, values are strings, quota 1 MB. */
  storage: { get(key: string): string | null; set(key: string, value: string): void };
  /** permission: network. https only, 2 MB response limit, 10 s timeout. */
  http: { fetch(url: string, options?: KgFetchOptions): Promise<KgFetchResponse> };
  readonly apiVersion: 1;
};
