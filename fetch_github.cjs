const https = require('https');
const options = {
  hostname: 'api.github.com',
  path: '/search/issues?q=' + encodeURIComponent('repo:arthenica/ffmpeg-kit Could not resolve com.arthenica:ffmpeg-kit'),
  headers: { 'User-Agent': 'Node.js' }
};

https.get(options, (resp) => {
  let data = '';
  resp.on('data', (chunk) => { data += chunk; });
  resp.on('end', () => { 
      let json = JSON.parse(data);
      if (json.items && json.items.length) {
          json.items.forEach(i => console.log(i.html_url, i.title));
      } else {
          console.log("No issues found");
          console.log(data);
      }
  });
}).on("error", (err) => { console.log("Error: " + err.message); });
