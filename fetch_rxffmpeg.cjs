const https = require('https');
https.get('https://jitpack.io/com/github/microshow/RxFFmpeg/4.9.0/RxFFmpeg-4.9.0.pom', (resp) => {
  console.log("Status: " + resp.statusCode);
}).on("error", (err) => { console.log("Error: " + err.message); });
