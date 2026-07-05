const https = require('https');

https.get('https://raw.githubusercontent.com/arthenica/ffmpeg-kit/main/android/README.md', (resp) => {
  let data = '';
  resp.on('data', (chunk) => { data += chunk; });
  resp.on('end', () => { console.log(data); });
}).on("error", (err) => { console.log("Error: " + err.message); });
