The current project we are working on is inside the directory QsPort 

Commands to do when u are ready to release the app and let GitHub actions build and release it:

git add .
git commit -m "<anything>"
git push
git tag v<whatever version>
git push origin v<version>

example:

git add CHANGELOG.md OldChangelog.md README.md app/build.gradle app/src
git commit -qm v4.5.3
git push
git tag v4.5.3
git push origin v4.5.3

then to test build do ./gradlew assembleDebug, tell me first so that I can test and when everythings ready I'll tell u and then u could release to github, don't forget to add stuff to changelog.md and update new stuff in readme.md

Because the system ui apks are inside your directory keep them inside there because I don't have apksigner and apktool and such inside mine because this is arm64 android, not your usual Linux environment so access them on your machine and then u could code on the custom connector aka my machine.

cd into the project directory ls to make sure u can access.