from pathlib import Path
import unittest
ROOT = Path(__file__).resolve().parents[1]

class ProjectIntegrationInventory(unittest.TestCase):
    def test_camera_recorder_and_duration_guard(self):
        source = (ROOT / 'app/src/main/java/ru/momento/app/ui/CameraScreen.kt').read_text()
        for token in ('VideoRecordEvent.Finalize', 'MediaMetadataRetriever', 'CaptureDuration.recorderLimit(effectiveMaxDurationMs)',
                      'val measured = readCaptureDuration(output, effectiveMaxDurationMs)',
                      'readCaptureDuration(filtered, effectiveMaxDurationMs)',
                      'CaptureDuration.canonicalDuration(it, maxDurationMs)', 'onSaved(finalOutput, savedDuration)'):
            self.assertIn(token, source)

    def test_account_bound_upload_and_idempotency_key(self):
        source = (ROOT / 'app/src/main/java/ru/momento/app/data/MomentUploadWorker.kt').read_text()
        for token in ('readVerifiedAccountId()', 'uploadRequestId', 'enqueueUniqueWork(',
                      '"momento_upload_$verifiedOwnerId", ExistingWorkPolicy.APPEND_OR_REPLACE',
                      'vault.readVerifiedAccountId() != expectedOwner', 'completeUpload('):
            self.assertIn(token, source)

    def test_no_unapproved_runtime_dependencies(self):
        gradle = (ROOT / 'app/build.gradle.kts').read_text()
        for token in ('media3-exoplayer', 'retrofit2', 'coil-compose', 'hilt-android'):
            self.assertNotIn(token, gradle)

if __name__ == '__main__':
    unittest.main()
