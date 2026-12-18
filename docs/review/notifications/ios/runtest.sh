# usage: runtest.sh <mode: tap|open|unpin> <warm|cold> <payload.json>
U=3589CD71-DEFC-43CF-B7A3-944060AB8447; T=/tmp/fd-925-tools; export PATH=$HOME/.maestro/bin:/opt/homebrew/bin:$PATH MAESTRO_DISABLE_UPDATE_CHECK=true
MODE=$1; STATE=$2; PAYLOAD=$3
cd $T; rm -f pushed ready banner-label action-shown app-state tree; echo $MODE > mode
xcrun simctl terminate $U com.code7.fandeck
nohup xcodebuild test-without-building -xctestrun /tmp/fd-925/build/dd/Build/Products/iosApp_iphonesimulator27.3-arm64.xctestrun -destination "platform=iOS Simulator,id=$U" -only-testing:BannerUITests/BannerTapUITests/testBanner > $T/test-$MODE-$STATE.log 2>&1 < /dev/null &
for i in $(seq 1 60); do [ -f ready ] && break; sleep 2; done
cat ready
if [ $STATE = warm ]; then
  xcrun simctl launch $U com.code7.fandeck; sleep 10
  timeout 60 maestro --device $U test $T/home.yaml | tail -1
else
  xcrun simctl terminate $U com.code7.fandeck
fi
xcrun simctl push $U com.code7.fandeck $PAYLOAD; touch pushed
sleep 3.5; xcrun simctl io $U screenshot $T/shots/b-$MODE-$STATE-banner.png | tail -0
for i in $(seq 1 40); do [ -f app-state ] && break; sleep 2; done
xcrun simctl io $U screenshot $T/shots/b-$MODE-$STATE-after.png | tail -0
echo "banner: $(cat banner-label 2>/dev/null)"; echo "app-state: $(cat app-state 2>/dev/null)"
grep -E "Test Case|error|passed|failed" $T/test-$MODE-$STATE.log | head -8
