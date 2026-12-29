"""离线模拟 Central 状态变化，确保仅发布完成时返回成功。"""

import io
import json
import os
import runpy
import unittest
from pathlib import Path
from unittest.mock import patch

DEPLOYMENT = "12345678-1234-1234-1234-123456789abc"


class CentralCheckTest(unittest.TestCase):
    def check_states(self, *states):
        responses = []
        for state in states:
            body = json.dumps({"deploymentId": DEPLOYMENT, "deploymentState": state})
            response = io.BytesIO(body.encode())
            response.status = 200
            responses.append(response)
        with patch.dict(os.environ, DEPLOYMENT_ID=DEPLOYMENT, CENTRAL_USER="test", CENTRAL_PASSWORD="test"), \
                patch("http.client.HTTPSConnection") as connection, patch("time.sleep"):
            client = connection.return_value
            client.getresponse.side_effect = responses
            runpy.run_path(str(Path(__file__).with_name("check-central.py")))
            self.assertEqual(client.request.call_count, len(states))
            for call in client.request.call_args_list:
                self.assertEqual(call.args[:2], ("POST", "/api/v1/publisher/status?id=" + DEPLOYMENT))

    def test_wait_until_published(self):
        self.check_states("VALIDATING", "VALIDATED", "PUBLISHING", "PUBLISHED")

    def test_failure_after_validation(self):
        with self.assertRaisesRegex(SystemExit, "Central"):
            self.check_states("VALIDATED", "PUBLISHING", "FAILED")


if __name__ == "__main__":
    unittest.main()
