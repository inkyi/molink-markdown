"""用内存中的首页副本验证版本不一致时会阻止发布。"""

from pathlib import Path
import runpy
import unittest
from unittest.mock import patch


class PublicationDocsTest(unittest.TestCase):
    def test_stale_installation_or_link(self):
        read = Path.read_text
        for name in ("README.md", "README.zh-CN.md"):
            for marker in ("editor-compose:", "releases/tag/v", "artifact/com.inkyi.markdown/editor-compose/"):
                with self.subTest(name=name, marker=marker):
                    def changed(path, *args, **kwargs):
                        text = read(path, *args, **kwargs)
                        return text.replace(marker, marker + "stale-", 1) if path.name == name else text

                    with patch.object(Path, "read_text", changed):
                        with self.assertRaisesRegex(SystemExit, name):
                            runpy.run_path("scripts/check-publications.py")


if __name__ == "__main__":
    unittest.main()
