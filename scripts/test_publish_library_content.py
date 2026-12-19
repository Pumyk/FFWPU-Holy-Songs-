import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from publish_library_content import build

class PublishTest(unittest.TestCase):
    def setUp(self):
        self.tmp = TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        for folder in ('native/app/src/main/assets','content/song-edits','content/books'):
            (self.root / folder).mkdir(parents=True)
        (self.root / 'native/app/src/main/assets/songs.json').write_text(json.dumps([
            {'id':'song-1','title':'First hymn','lyrics':'Original','number':'1'},
            {'id':'song-2','title':'Second hymn','lyrics':'Original','number':'2'},
        ]))
        (self.root / 'content/song-edits/song-1.txt').write_text('Original\n')
        self.old = {'version':1,'revision':4,'songs':[
            {'id':'song-2','title':'Second hymn','lyrics':'Manual correction','number':'2'}
        ],'books':[]}

    def read(self, prev):
        changed, data = build(self.root, prev)
        return changed, json.loads(data)

    def test_no_change_until_editor_saves_real_data(self):
        self.assertEqual(self.read(self.old), (False,self.old))
        (self.root / 'content/song-edits/song-1.txt').write_text('Corrected\n')
        changed, current = self.read(self.old)
        self.assertTrue(changed)
        self.assertEqual(current['revision'],5)
        self.assertEqual(current['songs'][0]['lyrics'],'Manual correction')
        self.assertEqual(current['songs'][1]['lyrics'],'Corrected')
        self.assertFalse(self.read(current)[0])
        (self.root / 'content/song-edits/song-1.txt').write_text('Original\n')
        self.assertEqual(self.read(current)[1]['songs'], self.old['songs'])

    def test_pdf_replacement_updates_digest_and_revision(self):
        p=self.root/'content/books/New-Book.pdf'
        p.write_bytes(b'%PDF-1.4\nexample-a\n%%EOF')
        _, first=self.read(self.old)
        self.assertEqual(first['books'][0]['title'],'New Book')
        p.write_bytes(b'%PDF-1.4\nexample-b\n%%EOF')
        changed, next_manifest=self.read(first)
        self.assertTrue(changed)
        self.assertEqual(next_manifest['revision'],6)
        self.assertEqual(next_manifest['books'][0]['id'],first['books'][0]['id'])
        self.assertNotEqual(next_manifest['books'][0]['sha256'],first['books'][0]['sha256'])
        p.unlink()
        with self.assertRaisesRegex(ValueError,'Published PDF missing'):
            self.read(next_manifest)

    def test_invalid_files_cannot_publish(self):
        p=self.root/'content/books/Failed.pdf'
        p.write_text('incomplete')
        with self.assertRaisesRegex(ValueError,'not a complete PDF'):
            self.read(self.old)

if __name__=='__main__':
    unittest.main()
