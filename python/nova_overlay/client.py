from __future__ import annotations
import json
import socket
import subprocess
import time
import threading
from typing import Any, Callable

HOST = "127.0.0.1"
PORT = 8765
EVENT_PORT = 8766
PACKAGE = "com.zk.nova"

def _send(payload: dict[str, Any]):
    raw = (json.dumps(payload, ensure_ascii=False) + "\n").encode()
    with socket.create_connection((HOST, PORT), timeout=2) as s:
        s.sendall(raw)
        data = s.recv(65536)
    return json.loads(data.decode()) if data else {}

def start_app():
    subprocess.run(
        ["am", "start", "-n", f"{PACKAGE}/.MainActivity"],
        check=False,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    time.sleep(0.4)

class Overlay:
    def __init__(self, title="NOVA", auto_start=True):
        self._callbacks = {}
        self._server = None
        if auto_start:
            start_app()
        self.title(title)

    def ping(self): return _send({"action": "ping"})
    def show(self): return _send({"action": "show"})
    def hide(self): return _send({"action": "hide"})
    def clear(self): return _send({"action": "clear"})
    def title(self, text): return _send({"action": "set_title", "text": text})
    def label(self, id, text):
        return _send({"action": "add_label", "id": id, "text": text})
    def button(self, id, text, callback: Callable | None = None):
        if callback: self._callbacks[id] = callback
        return _send({"action": "add_button", "id": id, "text": text})
    def toggle(self, id, text, value=False, callback: Callable | None = None):
        if callback: self._callbacks[id] = callback
        return _send({"action": "add_toggle", "id": id, "text": text, "value": value})
    def slider(self, id, text, value=0, min_value=0, max_value=1, callback: Callable | None = None):
        if callback: self._callbacks[id] = callback
        return _send({
            "action": "add_slider",
            "id": id,
            "text": text,
            "value": value,
            "min": min_value,
            "max": max_value,
        })
    def remove(self, id):
        return _send({"action": "remove", "id": id})
    def events(self, callback: Callable):
        self._server = EventServer(callback, self._callbacks)
        self._server.start()
        return self._server

class EventServer(threading.Thread):
    daemon = True

    def __init__(self, callback, callbacks):
        super().__init__()
        self.callback = callback
        self.callbacks = callbacks

    def run(self):
        with socket.socket() as srv:
            srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            srv.bind((HOST, EVENT_PORT))
            srv.listen(10)
            while True:
                conn, _ = srv.accept()
                with conn:
                    line = conn.makefile().readline()
                    if not line:
                        continue
                    event = json.loads(line)
                    fn = self.callbacks.get(event.get("id"))
                    if fn:
                        try:
                            fn(event)
                        except Exception:
                            pass
                    self.callback(event)
