"""Smoke test on one fresh hosted Android emulator with the official Fake Wallet."""
import os
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree as ET

if os.environ.get('GITHUB_ACTIONS') != 'true' or os.environ.get('ANDROID_SERIAL') != 'emulator-5554':
    raise RuntimeError('Requires a disposable CI emulator')

APP = 'com.kotlin_compose_minimal'
WALLET = 'com.solana.mobilewalletadapter.fakewallet'
OUT = Path('test-results')


def adb(*args):
    return subprocess.check_output(['adb', *args], timeout=23)


def capture(name):
    b = adb('exec-out', 'screencap', '-p')
    assert b.startswith(b'\x89PNG')
    (OUT / (name + '.png')).write_bytes(b)


def observe():
    adb('shell', 'uiautomator', 'dump', '/sdcard/palm.xml')
    tree = ET.fromstring(adb('exec-out', 'cat', '/sdcard/palm.xml'))
    return [(n.get('package'), n.get('text') or n.get('content-desc') or '', n.get('bounds'))
            for n in tree.iter('node') if n.get('enabled') == 'true']


def expect(stage, package, pattern, tap=True, timeout=38):
    deadline = time.monotonic() + timeout
    nodes = []
    while time.monotonic() < deadline:
        try:
            nodes = observe()
        except (subprocess.SubprocessError, ET.ParseError):
            time.sleep(1)
            continue
        for owner, text, bounds in nodes:
            if owner != package or not re.fullmatch(pattern, text, re.I | re.S):
                continue
            print('Verified', stage, 'at', round(time.monotonic() - start, 2), flush=True)
            capture(stage)
            if tap:
                x, y, u, v = map(int, re.findall(r'\d+', bounds))
                adb('shell', 'input', 'tap', str((x+u)//2), str((y+v)//2))
                time.sleep(1)
            return text
        time.sleep(.8)
    capture('unexpected-' + stage)
    print('Expected', stage, 'found', [(p, t[:92]) for p, t, _ in nodes if t and p in (APP, WALLET)][:18])
    raise RuntimeError('Missing ' + stage)


start = time.monotonic()
adb('shell', 'am', 'start', '-W', '-n', APP + '/.MainActivity')
expect('01-connect', APP, 'Connect(?: with Seeker| wallet| to Seeker)?')
expect('02-allow', WALLET, 'Authorize')
expect('03-sign', APP, 'Sign message')
expect('04-consent', WALLET, 'Authorize')
signed = expect('05-signed', APP, 'Signature: [1-9A-HJ-NP-Za-km-z]{132,136}', tap=False)
alphabet = '123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz'
n = 0
for char in signed.split(': ')[1]:
    n = 58*n + alphabet.index(char)
data = n.to_bytes((n.bit_length()+7)//8, 'big')
assert data[:-64] == b'Hello from Kotlin Compose Minimal!'
