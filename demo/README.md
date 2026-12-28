# AuraOS demo

This folder has a small demo of the AuraOS UI. It runs in a browser with a fake
bridge, so it does not need an Android phone.

`server.js` serves this folder on loopback (`127.0.0.1`). It uses only Node.js
built-in modules. You do not need Python, and you do not need to install npm
packages.

The server uses port 3000 by default. If port 3000 is busy, it tries the next
port.

## Start on a PC

1. Install Node.js from https://nodejs.org/ (version 18 or newer).
2. Open a terminal in the `demo` folder.
3. Run:

       node server.js

   To pick a port, add it as an argument:

       node server.js 8080

4. Open http://127.0.0.1:3000/ in a browser.
5. Press Ctrl+C in the terminal to stop the server.

You can also run `node demo/server.js` from the project root.

## Start on Termux (Android)

1. Install Termux from F-Droid or GitHub.
2. In Termux, install Node.js:

       pkg update
       pkg install nodejs

3. Go to the `demo` folder. For example:

       cd storage/downloads/aura_core_full_project/demo

4. Run the server:

       node server.js

5. Open http://127.0.0.1:3000/ in your phone browser. If you want Termux to
   open the page for you, run:

       termux-open-url http://127.0.0.1:3000/

6. Press Ctrl+C in Termux to stop the server.

If Termux prints "Permission denied" when you enter the folder, run
`termux-setup-storage` once and allow storage access.
