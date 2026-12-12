const { withAppBuildGradle } = require('expo/config-plugins');

module.exports = function withAndroidReleaseSigning(config) {
  return withAppBuildGradle(config, (result) => {
    const gradle = result.modResults;
    const signingConfigs = /^    signingConfigs \{/m;
    const releaseSigning = /(^        release \{\r?\n(?:[ \t]*\/\/[^\n]*\n)*)[ \t]*signingConfig signingConfigs\.debug$/m;

    if (gradle.language !== 'groovy' || !signingConfigs.test(gradle.contents) || !releaseSigning.test(gradle.contents)) {
      throw new Error('MOMENTO could not locate the Expo Android signing configuration.');
    }

    gradle.contents = gradle.contents.replace(signingConfigs, `    def releaseStoreFile = providers.gradleProperty('momentoReleaseStoreFile').orNull
    signingConfigs {
        if (releaseStoreFile) {
            release {
                storeFile file(releaseStoreFile)
                storePassword providers.gradleProperty('momentoReleaseStorePassword').get()
                keyAlias providers.gradleProperty('momentoReleaseKeyAlias').get()
                keyPassword providers.gradleProperty('momentoReleaseKeyPassword').get()
            }
        }`).replace(releaseSigning, '$1            signingConfig (releaseStoreFile ? signingConfigs.release : signingConfigs.debug)');

    return result;
  });
};
