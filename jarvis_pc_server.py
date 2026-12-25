"""
JARVIS GOD EYE - Windows Companion Server (Yerel Wi-Fi Köprüsü)
Güvenli kod çalıştırma + temel sistem komutları.

Kullanım:
  pip install flask
  set JARVIS_TOKEN=gizli-token
  python jarvis_pc_server.py
"""
import os
import re
import subprocess
import tempfile
from flask import Flask, request, jsonify

app = Flask(__name__)
TOKEN = os.environ.get("JARVIS_TOKEN", "degistir-beni")

# Tehlikeli kalıplar – engellenir
DANGEROUS_PATTERNS = [
    r"os\.system\s*\(",
    r"subprocess\.(call|run|Popen|check_output|check_call)\s*\(",
    r"__import__\s*\(",
    r"eval\s*\(",
    r"exec\s*\(",
    r"compile\s*\(",
    r"open\s*\([^)]*['\"]\/",
    r"shutil\.(rmtree|move|copy)",
    r"os\.(remove|unlink|rmdir|makedirs|chmod|chown|kill|system)",
    r"ctypes\.",
    r"winreg\.",
    r"socket\.",
    r"requests\.",
    r"urllib\.",
    r"http\.",
    r"ftplib\.",
    r"smtplib\.",
    r"pickle\.",
    r"marshal\.",
    r"importlib\.",
    r"__builtins__",
    r"globals\s*\(",
    r"locals\s*\(",
    r"getattr\s*\(",
    r"setattr\s*\(",
    r"delattr\s*\(",
    r"hasattr\s*\(",
    r"powershell.*-enc",
    r"Invoke-Expression",
    r"iex\s*\(",
    r"DownloadString",
    r"Net\.WebClient",
    r"Start-Process",
    r"Remove-Item\s+-Recurse",
    r"Format-Volume",
    r"Clear-Disk",
    r"rm\s+-rf",
    r"del\s+/[sfq]",
    r"rd\s+/s",
    r"format\s+",
    r"shutdown",
    r"restart-computer",
    r"Stop-Computer",
]

ALLOWED_ACTIONS = {
    "lock_screen",
    "run_python",
    "run_powershell",
    "run_cmd",
    "echo_test",
}


def authorized():
    return request.headers.get("X-Jarvis-Token") == TOKEN


def is_dangerous(code: str) -> bool:
    for pat in DANGEROUS_PATTERNS:
        if re.search(pat, code, re.IGNORECASE):
            return True
    return False


def run_python_safe(code: str, timeout: int = 8) -> dict:
    """Geçici dosyada sınırlı Python çalıştırır. Tehlikeli kalıplar engellenir."""
    if is_dangerous(code):
        return {"ok": False, "error": "Tehlikeli kod kalıbı engellendi (güvenlik)."}

    with tempfile.NamedTemporaryFile(mode="w", suffix=".py", delete=False, encoding="utf-8") as f:
        f.write(code)
        temp_path = f.name

    try:
        result = subprocess.run(
            ["python", temp_path],
            capture_output=True,
            text=True,
            timeout=timeout,
            cwd=tempfile.gettempdir(),
            env={**os.environ, "PYTHONIOENCODING": "utf-8"},
        )
        out = (result.stdout or "")[:4000]
        err = (result.stderr or "")[:2000]
        return {
            "ok": result.returncode == 0,
            "stdout": out,
            "stderr": err,
            "returncode": result.returncode,
        }
    except subprocess.TimeoutExpired:
        return {"ok": False, "error": f"Zaman aşımı ({timeout}s)."}
    except Exception as e:
        return {"ok": False, "error": str(e)}
    finally:
        try:
            os.unlink(temp_path)
        except OSError:
            pass


def run_shell_safe(code: str, shell: str = "powershell", timeout: int = 8) -> dict:
    if is_dangerous(code):
        return {"ok": False, "error": "Tehlikeli komut kalıbı engellendi (güvenlik)."}

    if shell == "powershell":
        cmd = ["powershell", "-NoProfile", "-NonInteractive", "-Command", code]
    else:
        cmd = ["cmd", "/c", code]

    try:
        result = subprocess.run(
            cmd,
            capture_output=True,
            text=True,
            timeout=timeout,
            cwd=tempfile.gettempdir(),
        )
        out = (result.stdout or "")[:4000]
        err = (result.stderr or "")[:2000]
        return {
            "ok": result.returncode == 0,
            "stdout": out,
            "stderr": err,
            "returncode": result.returncode,
        }
    except subprocess.TimeoutExpired:
        return {"ok": False, "error": f"Zaman aşımı ({timeout}s)."}
    except Exception as e:
        return {"ok": False, "error": str(e)}


@app.get("/status")
def status():
    if not authorized():
        return jsonify({"error": "unauthorized"}), 401
    return jsonify({
        "status": "ok",
        "host": os.environ.get("COMPUTERNAME", "PC"),
        "features": list(ALLOWED_ACTIONS),
    })


@app.post("/command")
def command():
    if not authorized():
        return jsonify({"error": "unauthorized"}), 401

    data = request.get_json(silent=True) or {}
    action = data.get("action", "")
    code = data.get("code", "")
    language = data.get("language", "python")

    if action not in ALLOWED_ACTIONS:
        return jsonify({"error": "unsupported_action", "allowed": list(ALLOWED_ACTIONS)}), 400

    if action == "lock_screen":
        subprocess.run(["rundll32.exe", "user32.dll,LockWorkStation"], check=False)
        return jsonify({"result": "locked", "ok": True})

    if action == "echo_test":
        return jsonify({"result": "pong", "ok": True})

    if action in ("run_python", "run_powershell", "run_cmd"):
        if not code or not isinstance(code, str) or len(code) > 8000:
            return jsonify({"error": "code empty or too long"}), 400

        if action == "run_python" or language == "python":
            result = run_python_safe(code)
        elif action == "run_powershell" or language == "powershell":
            result = run_shell_safe(code, shell="powershell")
        else:
            result = run_shell_safe(code, shell="cmd")

        return jsonify(result)

    return jsonify({"error": "unsupported_action"}), 400


if __name__ == "__main__":
    print(f"JARVIS PC Server başlatıldı. Token: {TOKEN[:4]}***  Port: 8765")
    print("İzin verilen eylemler:", ", ".join(ALLOWED_ACTIONS))
    app.run(host="0.0.0.0", port=8765, debug=False)
