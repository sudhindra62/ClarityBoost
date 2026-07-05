const https = require('https');
const options = {
  hostname: 'api.github.com',
  path: '/repos/arthenica/ffmpeg-kit/issues/411/comments',
  headers: { 'User-Agent': 'Node.js' }
};

https.get(options, (resp) => {
  let data = '';
  resp.on('data', (chunk) => { data += chunk; });
  resp.on('end', () => { 
      let json = JSON.parse(data);
      json.forEach(c => console.log(c.body.substring(0,200)));
  });
}).on("error", (err) => { console.log("Error: " + err.message); });
