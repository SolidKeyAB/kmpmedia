// Let the Web Audio test start an AudioContext without a user gesture (browsers otherwise keep it
// suspended until a tap/click). Test-only: real pages still need a gesture.
config.set({
    browsers: ['ChromeHeadlessAutoplay'],
    customLaunchers: {
        ChromeHeadlessAutoplay: {
            base: 'ChromeHeadless',
            flags: ['--autoplay-policy=no-user-gesture-required'],
        },
    },
});
