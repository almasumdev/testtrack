# Firestore rules tests

TestTrack's records live in the TestTrack API. The app uses Firestore for two things: it reads the
update gate's `config/app` document, and it deletes the push token an old version wrote under
`users/{uid}/tokens`. The rules in `../firestore.rules` allow exactly that and refuse everything
else.

```
cd firestore-tests
npm install
npm test
```

Needs the Firebase CLI and a JDK 21 or newer on `PATH` for the emulator. Nothing touches a real project: the
emulator runs locally against a throwaway project id.
