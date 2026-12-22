"""Loopback SMTP sink for synthetic browser tests only."""
from pathlib import Path
from socketserver import StreamRequestHandler, ThreadingTCPServer
import re
import sys
import os

os.umask(0o077)
root = Path(sys.argv[1])
root.mkdir(mode=0o700, exist_ok=True)
class SMTP(StreamRequestHandler):
    def send(self, line):
        self.wfile.write((line + "\r\n").encode())

    def handle(self):
        self.send("220 she-test ESMTP")
        recipient = None
        for raw in self.rfile:
            line = raw.decode(errors="replace").strip()
            command, _, argument = line.partition(" ")
            if command.upper() in {"EHLO","HELO"}:
                self.send("250 she-test")
            elif command.upper() == "RCPT":
                match = re.search(r"<([^<>]+)>", argument)
                recipient = match.group(1) if match else None
                self.send("250 OK" if recipient else "501 Invalid recipient")
            elif command.upper() == "DATA":
                self.send("354 End with a dot")
                message = []
                for raw in self.rfile:
                    if raw.strip() == b".":
                        break
                    message.append(raw.decode(errors="replace"))
                match = re.search(r"verification code is ([0-9]{6})", "".join(message))
                if recipient and match and re.fullmatch(r"[a-z0-9_@.\-]+",recipient):
                    target = root / recipient
                    temporary = target.with_suffix(".tmp")
                    temporary.write_text(match.group(1))
                    temporary.replace(target)
                self.send("250 Accepted")
            elif command.upper() == "QUIT":
                self.send("221 Bye")
                break
            else:
                self.send("250 OK")

with ThreadingTCPServer(("127.0.0.1", 2525), SMTP) as server:
    server.serve_forever()
