with open('/app/applet/app/src/main/res/values/strings.xml', 'r') as f:
    lines = f.readlines()

new_lines = []
for line in lines:
    if 'google_app_id' in line or 'google_api_key' in line or 'gcm_defaultSenderId' in line or 'project_id' in line or 'google_storage_bucket' in line or 'Firebase configuration strings' in line:
        continue
    new_lines.append(line)

with open('/app/applet/app/src/main/res/values/strings.xml', 'w') as f:
    f.writelines(new_lines)

print("Updated strings.xml")
