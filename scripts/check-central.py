"""只查询 Central 部署状态，保留人工发布。"""

import base64
import json
import os
import time
import uuid
from http.client import HTTPSConnection

deployment = str(uuid.UUID(os.environ["DEPLOYMENT_ID"]))
credentials = os.environ["CENTRAL_USER"] + ":" + os.environ["CENTRAL_PASSWORD"]
token = base64.b64encode(credentials.encode()).decode()
for attempt in range(60):
    if attempt:
        time.sleep(15)
    connection = HTTPSConnection("central.sonatype.com", timeout=25)
    try:
        connection.request("POST", "/api/v1/publisher/status?id=" + deployment,
                           headers={"Authorization": "Bearer " + token,
                                    "Accept": "application/json",
                                    "User-Agent": "molink-markdown-publisher/1.0"})
        response = connection.getresponse()
        if response.status in (429, 500, 502, 503, 504):
            print(f"Central HTTP {response.status}, retrying")
            continue
        if response.status != 200:
            raise SystemExit(f"Central HTTP {response.status} ({response.reason}, {response.getheader('Content-Type')})")
        result = json.load(response)
    except (TimeoutError, ConnectionError):
        continue
    finally:
        connection.close()
    if result["deploymentId"] != deployment:
        raise SystemExit("Unexpected deployment ID")
    state = result["deploymentState"]
    print(f"Central {deployment}: {state}", flush=True)
    if state in ("VALIDATED", "PUBLISHING", "PUBLISHED"):
        for package in result.get("purls") or []:
            print("Package:", package)
        break
    if state == "FAILED":
        raise SystemExit("Central validation errors: " + json.dumps(result.get("errors")))
else:
    raise SystemExit("Validation timed out. Recheck the same deployment ID without uploading again.")
