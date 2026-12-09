package app.privatemedia.browser.web

/**
 * JavaScript injected into every page of the site. It never talks to a native bridge:
 * everything is done inside the page, so no privileged surface is exposed to web content.
 */
object PageScripts {

    fun init(thumbWidth: Int, aggressive: Boolean): String {
        val rootMargin = if (aggressive) "120%" else "250%"
        return """
(function(){
  if(window.__pmbInit) return; window.__pmbInit=1;
  var W=$thumbWidth, RM='$rootMargin';
  try{ window.open=function(){return null;}; }catch(e){}
  document.addEventListener('click',function(e){
    try{
      var a=e.target&&e.target.closest?e.target.closest('a[target="_blank"]'):null;
      if(a){ a.target='_self'; }
    }catch(x){}
  },true);
  function isImg(u){ return /\.(jpe?g|png|webp|gif)(\?|$)/i.test(u); }
  function localPath(u){
    try{
      var x=new URL(u,location.href);
      if(x.hostname!==location.hostname) return null;
      if(!isImg(x.pathname)) return null;
      if(x.pathname.indexOf('/wp-content/')<0 && x.pathname.indexOf('/gallery/')<0) return null;
      if(x.pathname.indexOf('/cdn-cgi/image/')>=0) return null;
      return x.pathname;
    }catch(e){ return null; }
  }
  function fix(img){
    try{
      if(!img||img.tagName!=='IMG') return;
      var s=img.getAttribute('src');
      if(!s||s.indexOf('data:image')===0) return;
      if(img.dataset&&img.dataset.pmbFull&&img.src===img.dataset.pmbFull) return;
      var p=localPath(s);
      if(!p) return;
      var t='/cdn-cgi/image/width='+W+',quality=70'+p;
      if(img.dataset) img.dataset.pmbFull=t;
      img.setAttribute('decoding','async');
      if(!img.getAttribute('loading')) img.setAttribute('loading','lazy');
      img.src=t;
    }catch(e){}
  }
  function scan(root){
    try{
      if(!root) return;
      if(root.tagName==='IMG'){ fix(root); return; }
      if(root.querySelectorAll) root.querySelectorAll('img').forEach(fix);
    }catch(e){}
  }
  scan(document);
  try{
    new MutationObserver(function(ms){
      ms.forEach(function(m){
        if(m.type==='attributes'){ fix(m.target); return; }
        if(m.addedNodes) m.addedNodes.forEach(function(n){ if(n.nodeType===1) scan(n); });
      });
    }).observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['src']});
  }catch(e){}
  if('IntersectionObserver' in window){
    var io=new IntersectionObserver(function(es){
      es.forEach(function(en){
        var img=en.target;
        if(!img.dataset||!img.dataset.pmbFull) return;
        if(en.isIntersecting){
          if(img.src!==img.dataset.pmbFull) img.src=img.dataset.pmbFull;
        }else{
          if(img.src&&img.src.indexOf('data:image')!==0){
            img.src='data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7';
          }
        }
      });
    },{rootMargin:RM+' 0px'});
    setInterval(function(){
      document.querySelectorAll('img[data-pmb-full]').forEach(function(i){ io.observe(i); });
    },1500);
  }
  if('IntersectionObserver' in window){
    var vio=new IntersectionObserver(function(es){
      es.forEach(function(en){
        if(!en.isIntersecting){ try{ en.target.pause(); }catch(e){} }
      });
    },{threshold:0.05});
    setInterval(function(){
      document.querySelectorAll('video').forEach(function(v){ vio.observe(v); });
    },2000);
  }
  try{
    var st=document.createElement('style');
    st.textContent='.k2k-gallery-item,.k2k-card,.k2k-story-card{content-visibility:auto;contain-intrinsic-size:auto 240px}';
    (document.head||document.documentElement).appendChild(st);
  }catch(e){}
})();
""".trimIndent()
    }

    fun saveScroll(): String = "(function(){return Math.round(window.scrollY||0);})()"

    fun restoreScroll(y: Int): String = """
(function(){
  var y=$y,n=0;
  function go(){
    try{ window.scrollTo(0,y); }catch(e){}
    n++;
    if(n<12) setTimeout(go,140);
  }
  go();
})();
""".trimIndent()
}
