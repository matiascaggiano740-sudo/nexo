const fs=require('fs'), path=require('path');
const {Resvg}=require('@resvg/resvg-js');
const sharp=require('sharp');
const WORK=__dirname;
const OUT=process.argv[2]||path.join(WORK,'out');
const map=JSON.parse(fs.readFileSync(WORK+'/packmap.json','utf8'));
const arc=require(WORK+'/node_modules/@iconify-json/arcticons/icons.json');
const si=require(WORK+'/node_modules/@iconify-json/simple-icons/icons.json').icons;
const logos=require(WORK+'/node_modules/@iconify-json/logos/icons.json').icons;
const only=process.argv[3]||'all';
function arcSvg(name,size){
  const set=arc.icons[name]||(arc.aliases&&arc.aliases[name]&&arc.icons[arc.aliases[name].parent]);
  if(!set) return null;
  const w=set.width||arc.width||48,h=set.height||arc.height||48;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${w} ${h}" color="#FFFFFF">${set.body}</svg>`;
}
function siSvg(name,hex,size){
  const set=si[name]; if(!set) return null;
  const w=set.width||24,h=set.height||24;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${w} ${h}" color="#${hex||'1B3A6B'}">${set.body}</svg>`;
}
function logoSvg(name,size){
  const set=logos[name]||(logos.aliases&&logos.aliases[name]&&logos.icons[logos.aliases[name].parent]);
  if(!set) return null;
  const w=set.width||256,h=set.height||256;
  const sc=size/Math.max(w,h); const ox=(size-w*sc)/2, oy=(size-h*sc)/2;
  return `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}"><g transform="translate(${ox} ${oy}) scale(${sc})">${set.body}</g></svg>`;
}
function renderSvg(svg){ return new Resvg(svg,{fitTo:{mode:'width',value:parseInt(svg.match(/width="(\d+)"/)[1])}}).render().asPng(); }
(async()=>{
  const sets={arc:new Set(),si:new Set(),logo:new Map()};
  for(const [pkg,e] of Object.entries(map)){
    if(e.a) sets.arc.add(e.a);
    if(e.s) sets.si.add(e.s);
    if(e.l) sets.logo.set(e.l,true);
  }
  fs.mkdirSync(OUT,{recursive:true});
  for(const d of ['arc','si','logo']) fs.mkdirSync(path.join(OUT,d),{recursive:true});
  fs.writeFileSync(path.join(OUT,'map.json'),JSON.stringify(map));
  async function doArc(){
    let n=0,missing=0;
    for(const name of sets.arc){
      const f=path.join(OUT,'arc',name+'.webp');
      if(fs.existsSync(f)){continue;}
      const svg=arcSvg(name,96);
      if(!svg){missing++;continue;}
      try{ const png=renderSvg(svg); await sharp(png).webp({lossless:true,effort:4}).toFile(f); n++; }catch(e){ missing++; } if(n%2000===0) console.log('arc',n);
    }
    console.log('arc done',n,'missing',missing);
  }
  async function doSi(){
    let n=0,missing=0;
    for(const name of sets.si){
      const f=path.join(OUT,'si',name+'.webp');
      if(fs.existsSync(f)) continue;
      let hex='1B3A6B';
      for(const e of Object.values(map)){ if(e.s===name && e.c){ hex=e.c; break; } }
      const svg=siSvg(name,hex,144);
      if(!svg){missing++;continue;}
      try{ const png=renderSvg(svg); await sharp(png).webp({lossless:true,effort:4}).toFile(f); n++; }catch(e){ missing++; }
    }
    console.log('si done',n,'missing',missing);
  }
  async function doLogo(){
    let n=0,missing=0;
    for(const name of sets.logo.keys()){
      const f=path.join(OUT,'logo',name+'.webp');
      if(fs.existsSync(f)) continue;
      const svg=logoSvg(name,160);
      if(!svg){missing++;continue;}
      try{ const png=renderSvg(svg); await sharp(png).webp({quality:92,alphaQuality:100,effort:4}).toFile(f); n++; }catch(e){ missing++; }
    }
    console.log('logo done',n,'missing',missing);
  }
  await doLogo(); await doSi(); await doArc();
})();
