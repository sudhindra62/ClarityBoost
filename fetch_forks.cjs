const https = require('https');
const options = {
  hostname: 'api.github.com',
  path: '/search/repositories?q=ffmpeg-kit+android&sort=stars',
  headers: { 'User-Agent': 'Node.js' }
};

https.get(options, (resp) => {
  let data = '';
  resp.on('data', (chunk) => { data += chunk; });
  resp.on('end', () => { 
      let json = JSON.parse(data);
      if (json.items && json.items.length) {
          json.items.slice(0, 5).forEach(i => console.log(i.full_name, i.html_url));
      } else {
          console.log("No repos found");
      }
  });
}).on("error", (err) => { console.log("Error: " + err.message); });
