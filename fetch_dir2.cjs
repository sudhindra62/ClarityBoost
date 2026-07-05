const https = require('https');
https.get('https://repo1.maven.org/maven2/com/github/arthenica/', (resp) => {
  let data = '';
  resp.on('data', (chunk) => { data += chunk; });
  resp.on('end', () => { console.log("Status: " + resp.statusCode); console.log(data); });
}).on("error", (err) => { console.log("Error: " + err.message); });
