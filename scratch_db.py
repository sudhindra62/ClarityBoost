import subprocess, sqlite3, os

adb_path = r'C:\ClarityBoost_AIStudio\android_sdk\platform-tools\adb.exe'

for fname in ['clarityboost_app.db', 'clarityboost_app.db-wal', 'clarityboost_app.db-shm']:
    cmd = [adb_path, '-s', 'emulator-5554', 'exec-out', 'run-as', 'com.clarityboost.app', 'cat', f'databases/{fname}']
    try:
        data = subprocess.check_output(cmd)
        with open(fname, 'wb') as f:
            f.write(data)
        print(f'Wrote {fname}, bytes: {len(data)}')
    except Exception as e:
        print(f'Could not get {fname}: {e}')

conn = sqlite3.connect('clarityboost_app.db')
c = conn.cursor()
c.execute("SELECT name FROM sqlite_master WHERE type='table'")
print('Tables:', c.fetchall())

c.execute('SELECT jobId, status, progress, localEnhancedPath, originalWidth, originalHeight, resultWidth, resultHeight, processingTimeMs, createdAt, completedAt FROM enhancement_jobs')
for row in c.fetchall():
    print('JOB:', row)

conn.close()

for fname in ['clarityboost_app.db', 'clarityboost_app.db-wal', 'clarityboost_app.db-shm']:
    if os.path.exists(fname):
        os.remove(fname)
