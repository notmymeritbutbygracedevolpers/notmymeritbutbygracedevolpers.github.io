"""Plugs the virtual Epson L3150 into a phone with the finished release APK, and prints on it. Usage: release_usb.py APK PICTURES"""
import socket, sys, time
import screen
from screen import finish, install, picture, tap, tap_if_there, wait

APK, screen.folder = sys.argv[1:3]


def printer(command):
    with socket.create_connection(("127.0.0.1", 9200)) as s:
        s.sendall((command + "\n").encode())
        return s.makefile().readline().strip()


printer("save usb-before-release")
install(APK)
tap("Start")
wait("EPSON L3150 Series")
start = time.time()
tap("Allow and connect")
tap("OK")
wait("On the USB cable")
print(f"ok    ready {time.time() - start:.0f} s after the button, including the time to read the screen")
picture("usb-ready")
tap("Printer details")
tap("Print test page")
time.sleep(3)
tap_if_there("Allow")
wait("Sent", 120)
picture("usb-printed")
print("ok    test page sent,", printer("save usb-release"))
tap("Home")
tap("Scan")
tap("On the USB cable, ready to scan")
tap("Look first")
time.sleep(4)
wait("Look first", 120)
picture("usb-scan-look")
tap("Scan")
wait("Filters", 120)
picture("usb-scan-page")
print("ok    a page was scanned over the cable:", printer("scans"))
finish()
