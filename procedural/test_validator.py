import hashlib
import json
import tempfile
import unittest
from pathlib import Path

import validator


class ValidatorTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.folder = Path(self.temp.name)
        self.data = b'video-placeholder'
        self.video = self.folder / 'scene.mp4'
        self.video.write_bytes(self.data)
        self.entry = {
            'resolution': [4000, 4000],
            'sha256': hashlib.sha256(self.data).hexdigest(),
        }

    def tearDown(self):
        self.temp.cleanup()

    def write_manifest(self, value):
        (self.folder / 'manifest.json').write_text(json.dumps(value), encoding='utf-8')

    def test_valid_package_passes(self):
        self.write_manifest({'scene.mp4': self.entry})
        errors, checked = validator.validate_package(self.folder, validator.PROFILE_RULES)
        self.assertEqual((errors, checked), ([], 1))

    def test_manifest_entry_without_file_is_reported(self):
        self.write_manifest({'scene.mp4': self.entry, 'missing.mp4': self.entry})
        errors, checked = validator.validate_package(self.folder, validator.PROFILE_RULES)
        self.assertEqual(checked, 1)
        self.assertTrue(any('missing.mp4' in error and 'отсутствует' in error for error in errors))

    def test_file_without_manifest_entry_is_reported(self):
        self.write_manifest({})
        errors, checked = validator.validate_package(self.folder, validator.PROFILE_RULES)
        self.assertEqual(checked, 1)
        self.assertTrue(any('scene.mp4' in error and 'не описан' in error for error in errors))

    def test_missing_manifest_is_reported(self):
        errors, checked = validator.validate_package(self.folder, validator.PROFILE_RULES)
        self.assertEqual(checked, 0)
        self.assertTrue(any('manifest.json' in error for error in errors))

    def test_malformed_json_is_reported_not_raised(self):
        (self.folder / 'manifest.json').write_text('{broken', encoding='utf-8')
        errors, checked = validator.validate_package(self.folder, validator.PROFILE_RULES)
        self.assertEqual(checked, 0)
        self.assertTrue(any('manifest.json' in error for error in errors))

    def test_invalid_manifest_fields_are_reported(self):
        self.write_manifest({'scene.mp4': {'resolution': [0, -1], 'sha256': 'bad'}})
        errors, checked = validator.validate_package(self.folder, validator.PROFILE_RULES)
        self.assertEqual(checked, 1)
        self.assertTrue(any('неверные resolution или sha256' in error for error in errors))


if __name__ == '__main__':
    unittest.main()
