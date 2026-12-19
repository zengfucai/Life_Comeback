"""读取 adb uiautomator dump 并打印可交互节点（文本/输入框/可点击）及中心坐标。
用法：python scripts/ui_dump.py
"""
import re
import subprocess
import sys

ADB = r"D:\AndroidTool\AndroidSDK\platform-tools\adb.exe"


def main():
    if len(sys.argv) > 1 and sys.argv[1] == "--tap":
        # python ui_dump.py --tap "文本"  按文本精确匹配后点击中心
        target = sys.argv[2]
        subprocess.run([ADB, "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
        xml = subprocess.run([ADB, "shell", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "ignore")
        for m in re.finditer(r"<node [^>]*?/?>", xml):
            t = m.group(0)
            tx = re.search(r'text="([^"]*)"', t)
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
            if tx and b and tx.group(1) == target:
                x = (int(b.group(1)) + int(b.group(3))) // 2
                y = (int(b.group(2)) + int(b.group(4))) // 2
                print(f"tap {target!r} at ({x},{y})")
                subprocess.run([ADB, "shell", "input", "tap", str(x), str(y)])
                return
        print("NOT FOUND:", target)
        return
    subprocess.run([ADB, "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    xml = subprocess.run([ADB, "shell", "cat", "/sdcard/ui.xml"], capture_output=True).stdout.decode("utf-8", "ignore")
    for m in re.finditer(r"<node [^>]*?/?>", xml):
        t = m.group(0)
        tx = re.search(r'text="([^"]*)"', t)
        cls = re.search(r'class="([^"]*)"', t)
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', t)
        clk = re.search(r'clickable="([^"]*)"', t)
        txt = tx.group(1) if tx else ""
        cl = cls.group(1).split(".")[-1] if cls else ""
        if txt or "EditText" in cl or (clk and clk.group(1) == "true"):
            bb = ""
            if b:
                x1, y1, x2, y2 = map(int, b.groups())
                bb = f"[{x1},{y1}][{x2},{y2}] c=({(x1+x2)//2},{(y1+y2)//2})"
            print(cl, repr(txt)[:60], bb, "CLICK" if clk and clk.group(1) == "true" else "")


if __name__ == "__main__":
    main()