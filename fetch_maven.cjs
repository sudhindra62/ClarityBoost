const https = require('https');
const options = {
  hostname: 'search.maven.org',
  path: '/solrsearch/select?q=ffmpeg&core=gav&wt=json&rows=30',
  headers: { 'User-Agent': 'Mozilla/5.0' }
};

https.get(options, (resp) => {
  let data = '';
  resp.on('data', (chunk) => { data += chunk; });
  resp.on('end', () => { 
      let json = JSON.parse(data);
      if (json.response && json.response.docs) {
          json.response.docs.forEach(i => console.log(i.g + ":" + i.a + ":" + i.v));
      }
  });
}).on("error", (err) => { console.log("Error: " + err.message); });
