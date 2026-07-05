const https = require('https');
https.get('https://repo1.maven.org/maven2/com/arthenica/mobile-ffmpeg-min-gpl/4.4/mobile-ffmpeg-min-gpl-4.4.pom', (resp) => {
  console.log("Status: " + resp.statusCode);
}).on("error", (err) => { console.log("Error: " + err.message); });
