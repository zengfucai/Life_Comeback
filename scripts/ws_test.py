"""WebSocket 端到端验证：连接 /ws/game?token=... 并接收 Quartz 定时 tick 广播的 TICK 帧。
用法：python scripts/ws_test.py [port]  （需要该实例已开启 Quartz 自动 tick）
"""
import base64
import json
import os
import socket
import struct
import sys
import time
import urllib.request

PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 8082
BASE = f"http://localhost:{PORT}"


def http_json(method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode())


def ws_handshake(token):
    s = socket.create_connection(("localhost", PORT), timeout=10)
    key = base64.b64encode(os.urandom(16)).decode()
    req = (f"GET /ws/game?token={token} HTTP/1.1\r\nHost: localhost:{PORT}\r\n"
           f"Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: {key}\r\n"
           f"Sec-WebSocket-Version: 13\r\n\r\n")
    s.sendall(req.encode())
    resp = b""
    while b"\r\n\r\n" not in resp:
        chunk = s.recv(4096)
        if not chunk:
            break
        resp += chunk
    head = resp.split(b"\r\n\r\n", 1)[0].decode("latin1")
    return s, head


def read_frame(s):
    def recv_exact(n):
        buf = b""
        while len(buf) < n:
            chunk = s.recv(n - len(buf))
            if not chunk:
                raise EOFError
            buf += chunk
        return buf
    b1, b2 = recv_exact(2)
    opcode = b1 & 0x0F
    ln = b2 & 0x7F
    if ln == 126:
        ln = struct.unpack(">H", recv_exact(2))[0]
    elif ln == 127:
        ln = struct.unpack(">Q", recv_exact(8))[0]
    payload = recv_exact(ln) if ln else b""
    if opcode == 0x9:  # ping -> pong
        mask = os.urandom(4)
        masked = bytes(b ^ mask[i % 4] for i, b in enumerate(payload))
        s.sendall(bytes([0x8A, 0x80 | len(payload)]) + mask + masked)
        return None
    return payload.decode("utf-8", "ignore")


def main():
    uname = "ws_user_" + str(int(time.time() * 1000) % 100000)
    auth = http_json("POST", "/api/auth/register", {"username": uname, "password": "secret123", "displayName": "WS测试"})["data"]
    token = auth["token"]
    print("registered:", uname)

    # 1) 无效 token 应被拒绝
    s0, head0 = ws_handshake("invalid-token")
    status_line = head0.split("\r\n")[0]
    print("invalid token handshake ->", status_line)
    s0.close()
    assert "101" not in status_line, "无效 token 不应握手成功"

    # 2) 有效 token 握手并等待 TICK 广播
    s, head = ws_handshake(token)
    print("valid token handshake ->", head.split("\r\n")[0])
    assert "101" in head, head
    s.settimeout(20)
    deadline = time.time() + 20
    tick = None
    while time.time() < deadline:
        frame = read_frame(s)
        if not frame:
            continue
        msg = json.loads(frame)
        print("frame type=", msg.get("type"), "keys=", sorted(msg.keys())[:8])
        if msg.get("type") == "TICK":
            tick = msg
            break
    s.close()
    assert tick is not None, "20 秒内未收到 TICK 广播"
    w = tick["world"]
    print("TICK ok: gameDay=%s totalMoney=%s conserved=%s summary=%s" % (tick["gameDay"], tick["totalMoney"], w["moneyConserved"], tick["summary"]))
    assert tick["gameDay"] >= 2 and w["moneyConserved"] is True
    print("WS-TEST-PASS")


if __name__ == "__main__":
    main()