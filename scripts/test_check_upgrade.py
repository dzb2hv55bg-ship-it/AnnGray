import unittest
from check_upgrade import check

class UpgradeGate(unittest.TestCase):
    package = "package: name='ru.momento.app' versionCode='41'"
    signer = 'Signer #1 certificate SHA-256 digest: ' + 'ab'*32

    def test_exact_signer_and_increasing_version(self):
        self.assertEqual(41, check(self.package, self.signer, ':'.join(['AB']*32), 40))

    def test_reject_unsafe_updates(self):
        for apk, cert, expected, version in [
            (self.package.replace('app', 'other'), self.signer, 'ab'*32, 40),
            (self.package, self.signer, 'aa'*32, 40),
            (self.package, self.signer, '', 40),
            (self.package, '', 'ab'*32, 40),
            (self.package, self.signer+'\n'+self.signer.replace('ab','cd'), 'ab'*32, 40),
            (self.package, self.signer, 'ab'*32, 41),
            (self.package, self.signer, 'ab'*32, 42),
        ]:
            with self.subTest(apk=apk, version=version), self.assertRaises(ValueError):
                check(apk, cert, expected, version)

if __name__ == '__main__':
    unittest.main()
