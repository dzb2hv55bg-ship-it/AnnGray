const { withGradleProperties } = require('expo/config-plugins');

const defaults = {
  'org.gradle.jvmargs': '-Xmx1536m -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8',
  'org.gradle.workers.max': '2',
  'org.gradle.parallel': 'false',
  'kotlin.compiler.execution.strategy': 'in-process',
};

module.exports = function withAndroidBuildResources(config) {
  return withGradleProperties(config, (result) => {
    const properties = result.modResults.filter(
      (entry) => entry.type !== 'property' || !Object.hasOwn(defaults, entry.key),
    );
    for (const [key, value] of Object.entries(defaults)) {
      properties.push({ type: 'property', key, value });
    }
    result.modResults = properties;
    return result;
  });
};
