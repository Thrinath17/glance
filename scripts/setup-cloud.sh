#!/bin/zsh
# Deploys the Glance cloud feed (functions codebase "glance" only) into your Firebase project (Blaze plan).
# Needs: firebase CLI logged in, .firebaserc (copy .firebaserc.example), feed/.env (copy feed/.env.example).
# Prints the frame key; pass it to scripts/configure-frame.sh as KEY.
set -e
ROOT=${0:A:h:h}; cd $ROOT
P=${FIREBASE_PROJECT:-$(python3 -c "import json; print(json.load(open('.firebaserc'))['projects']['default'])")}
[ -f feed/.env ] || { echo "Create feed/.env from feed/.env.example first"; exit 1; }
if ! firebase functions:secrets:access GLANCE_KEY --project $P >/dev/null 2>&1; then
  K=$(mktemp); openssl rand -hex 24 | tr -d '\n' > $K
  firebase functions:secrets:set GLANCE_KEY --project $P --data-file=$K; rm -f $K
fi
(cd feed && npm install --omit=dev --no-audit --no-fund)
firebase deploy --only functions:glance --project $P --non-interactive || true
firebase functions:artifacts:setpolicy --project $P --location us-central1 --days 1 --force
echo
echo "Feed URL: https://us-central1-$P.cloudfunctions.net"
echo "Frame key: $(firebase functions:secrets:access GLANCE_KEY --project $P)"
