package web.counter

// Serve a self-contained page from either binary, independent of its working directory.
fun counterPage(): String = """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>日和咖啡 · 点单台</title>
<style>
:root{--ink:#193e35;--green:#16513d;--muted:#65766e;--line:#deded3;--cream:#f7f6ef;--accent:#ee9c46}
*{box-sizing:border-box}
body{margin:0;background:var(--cream);color:var(--ink);font:15px/1.5 -apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif}
h1,h2,h3,p{margin:0}
button,input{font:inherit;color:inherit}
button{border:0;cursor:pointer;background:none;padding:0;touch-action:manipulation}
button:disabled{cursor:default}
button:focus-visible,input:focus-visible{outline:3px solid #e18c32;outline-offset:3px}
[hidden]{display:none!important}
.wrap{width:min(1216px,92%);margin:auto}
.row{display:flex;align-items:center;gap:10px}
.spread{justify-content:space-between}
.icon{width:20px;height:20px;fill:none;stroke:currentColor;stroke-width:1.8;stroke-linecap:round;stroke-linejoin:round;flex:none}
header{background:#fffef9;border-bottom:1px solid var(--line)}
header .wrap{height:86px;display:grid;grid-template-columns:1fr auto 1fr;align-items:center}
.brand{gap:12px;font-size:22px;letter-spacing:2px;line-height:1.3;font-weight:750}
.brand small{display:block;font:700 10px/1.7 Arial,sans-serif;letter-spacing:2.1px}
.logo{width:51px;height:51px}
nav{background:#efefe7;border-radius:30px;padding:5px;display:flex;gap:2px}
nav button,.tabs button{display:flex;align-items:center;justify-content:center;gap:8px;font-size:14px;font-weight:600;border-radius:24px;padding:10px 23px}
nav button[aria-pressed=true],.tabs button[aria-pressed=true]{background:var(--green);color:white}
nav button[aria-pressed=false]:hover,.tabs button[aria-pressed=false]:hover{background:#e5e8db}
.count{min-width:20px;font:600 12px/20px Arial;background:#ead7b2;color:#49371e;border-radius:12px;padding:0 5px}
.connection{justify-self:end;color:var(--muted);font-size:14px}
#light{width:8px;height:8px;border-radius:50%;background:#c66b46;box-shadow:0 0 0 4px #f7eae1}
.online #light{background:#378557;box-shadow:0 0 0 4px #e7f3e7}
time{border-left:1px solid var(--line);padding-left:18px;margin-left:8px;font:600 18px/1.25 ui-monospace,monospace;color:var(--ink)}
main{padding:38px 0 64px}
#desk{display:grid;grid-template-columns:minmax(0,1fr) 350px;gap:34px;align-items:start}
.heading{margin:0 0 21px}
h1{font-size:27px;letter-spacing:1px}
.tabs{gap:5px}
.tabs button{padding:7px 18px;color:#51675e;font-weight:500}
#menu{display:grid;gap:18px;grid-template-columns:repeat(3,minmax(0,1fr))}
.drink{position:relative;display:flex;flex-direction:column;overflow:hidden;text-align:left;background:#fffefa;border-radius:18px;border:1px solid #173f3114;box-shadow:0 2px 5px #32311705;transition:transform .16s,border-color .16s}
.drink:not(:disabled):hover{transform:translateY(-3px);border-color:#95b3a1}
.drink:active{transform:scale(.99)}
.picture{width:100%;display:grid;place-items:center;background:var(--tint)}
.illustration{width:100%;height:clamp(146px,13vw,184px);display:block}
.details{width:100%;padding:14px 18px 15px}
.details b{display:block;font-size:17px;margin-bottom:3px}
.money{font:600 18px/1.4 ui-rounded,"Avenir Next",Arial,sans-serif;font-variant-numeric:tabular-nums}
.money small{font-size:.75em;margin-right:2px}
.plus{display:grid;place-items:center;width:34px;height:34px;border-radius:50%;background:#edf2e9;color:var(--green)}
.drink:hover .plus,.drink.chosen .plus,.badge{background:var(--green);color:#fff}
.badge{position:absolute;top:12px;right:12px;border-radius:20px;font:600 13px/24px Arial;min-width:24px;text-align:center;padding:0 6px}
.receipt{background:#fffefa;border:1px solid var(--line);border-top:5px solid var(--green);border-radius:12px 12px 0 0;box-shadow:0 8px 22px #3a34140a;padding:21px 23px 23px;position:relative;display:flex;flex-direction:column;min-height:calc(2 * clamp(146px,13vw,184px) + 250px)}
.receipt:after{content:"";position:absolute;bottom:-9px;left:-1px;right:-1px;height:10px;background:linear-gradient(135deg,#fffefa 50%,transparent 51%) 0 0/16px 10px,linear-gradient(-135deg,#fffefa 50%,transparent 51%) 0 0/16px 10px}
.receipt h2{font-size:20px}
.receipt .title{padding-bottom:17px;border-bottom:1px dashed #d4d8ce}
.quiet{font-size:14px;color:var(--muted);padding:5px}
.quiet:disabled{opacity:.48}
.quiet:enabled:hover{text-decoration:underline}
#empty{flex:1;display:grid;place-content:center;justify-items:center;color:var(--muted);padding:24px 0 28px;gap:13px;font-size:14px}
#empty svg{width:122px}
#lines{flex:1;margin-bottom:14px}
.line{padding:15px 0;border-bottom:1px solid #efefe8}
.line b{flex:1;font-size:15px}
.step{border-radius:12px;background:#f0f1eb;gap:0}
.step button{width:29px;height:31px;display:grid;place-items:center}
.step .icon{width:15px}
.step span{min-width:22px;text-align:center;font-weight:600}
.line .money{font-size:15px;min-width:61px;text-align:right}
input{border:1px solid #dedfd4;border-radius:11px;width:100%;padding:11px 13px;background:#fbfbf6}
input::placeholder{color:#7d877e;font-size:14px}
.total{border-top:1px dashed #cfd5ca;margin:20px 0 17px;padding-top:16px;font-weight:600}
.total span{font-size:13px;color:var(--muted);font-weight:400;margin-left:7px}
.total .money{font-size:27px}
.primary{background:var(--green);color:#fff;font-weight:600;display:flex;gap:10px;align-items:center;justify-content:center;width:100%;padding:13px;border-radius:12px}
.primary:hover{background:#0c402e}
.primary:disabled{background:#dce4da;color:#77897e}
.primary .icon{width:18px}
#board .heading{margin-bottom:25px}
.lanes{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:20px;align-items:start}
.lane{padding:17px;border-radius:18px;background:#f1ebdb}
.lane:nth-child(2){background:#e5ebe9}
.lane:nth-child(3){background:#e5ecdc}
.lane h2{font-size:18px;margin:0 0 16px 3px}
.lane h2 span{display:inline-block;background:#ffffffab;margin-left:10px;border-radius:16px;min-width:26px;text-align:center;font:600 14px/26px Arial}
.blank{text-align:center;color:var(--muted);padding:46px 0 58px}
.ticket{border:1px solid #19281d0a;border-radius:14px;padding:18px;background:#fffefa}
.ticket+.ticket{margin-top:12px}
.ticket h3{font-size:19px;overflow-wrap:anywhere}
.ticket p{line-height:1.9}
.ticket .row{gap:12px;margin-top:14px}
.ticket .primary{flex:1;font-size:14px;padding:9px}
.ticket .list{border-top:1px dashed var(--line);margin:12px 0;padding-top:10px}
.ticket .list span{float:right;font-variant-numeric:tabular-nums}
#toast{pointer-events:none;position:fixed;z-index:3;bottom:25px;left:50%;transform:translateX(-50%);color:white;background:#223e35;box-shadow:0 5px 20px #193e3524;padding:12px 23px;max-width:90%;border-radius:40px;text-align:center}
#notice{background:#ffedcc;border-radius:12px;margin-bottom:16px;padding:12px}
#notice button{text-decoration:underline;margin-left:10px}
@media(max-width:1040px){
 #desk{grid-template-columns:minmax(0,1fr) 315px;gap:22px}
 #menu{gap:12px}.details{padding:11px 12px}.details b{font-size:15px}
 .receipt{padding:18px}.line{gap:5px}.wrap{width:95%}
}
@media(max-width:900px){
 #menu{grid-template-columns:repeat(2,minmax(0,1fr))}
 .lanes{gap:12px}.lane{padding:10px}.ticket{padding:12px}
 .receipt{position:sticky;top:12px}.brand{font-size:19px}
 nav button{padding:9px 14px}time{display:none}
}
@media(max-width:720px){
 .wrap{width:calc(100% - 32px)}
 header .wrap{height:auto;grid-template-columns:1fr auto;padding:14px 0;gap:14px}
 .logo{width:43px;height:43px}.brand small{font-size:9px}
 nav{grid-column:1/-1;grid-row:2}nav button{flex:1;padding:8px}
 main{padding:22px 0 44px}
 #desk,.lanes{grid-template-columns:1fr}
 .heading{margin-bottom:14px}h1{font-size:22px}
 .tabs button{padding:6px 11px;font-size:13px}
 .illustration{height:133px}.money{font-size:16px}.plus{width:29px;height:29px}
 .details{gap:2px}
 .receipt{min-height:0;position:relative;top:0;scroll-margin-top:10px}
 #empty{padding:16px 0}#empty svg{width:75px}
 .lane{padding:15px}.ticket{padding:16px}.blank{padding:15px 0 22px}
 #jump:not([hidden]){display:flex;position:sticky;bottom:12px;box-shadow:0 4px 16px #193e352b}
}
@media(min-width:721px){#jump{display:none}}
@media(prefers-reduced-motion:reduce){*{transition:none!important}}
</style>
</head>
<body>
<svg width="0" height="0" aria-hidden="true" style="position:absolute">
<defs>
  <path id="add" d="M5 12h14M12 5v14"/>
  <path id="minus" d="M5 12h14"/>
  <path id="arrow" d="M4 12h16m-7-7 7 7-7 7"/>
  <path id="bag" d="M5 7h14l1.5 14h-17zM9 10V6a3 3 0 0 1 6 0v4"/>
  <path id="store" d="M4 11v10h16V11M2 10l2-7h16l2 7a2.5 2.5 0 0 1-5 0 2.5 2.5 0 0 1-5 0 2.5 2.5 0 0 1-5 0 2.5 2.5 0 0 1-5 0ZM9 21v-6h6v6"/>
  <path id="boardIcon" d="M8 4H4v17h16V4h-4M8 3h8v4H8zM8 12h8m-8 4h5"/>
  <g id="logo">
    <circle cx="28" cy="28" r="28" fill="#16513d"/>
    <path d="M14 25a12 12 0 0 1 24 0" fill="#f7b957"/>
    <path fill="none" stroke="#f7b957" stroke-linecap="round" stroke-width="2" d="M26 6v3m-9-1 1.6 3m-9 3.5 2.8 1.6M35 8l-1.5 3m8.5 3-2.7 2"/>
    <path fill="#fffbea" d="M11 27h29c-1 20-27 20-29 0"/>
    <path d="M38 28c13-1 8 10-3 9m-20 8h22" fill="none" stroke="#fffbea" stroke-width="3.2" stroke-linecap="round"/>
  </g>
  <g id="spark" fill="#fffef4"><path d="M0-11Q1-1 8 0Q1 1 0 11Q-1 1-8 0Q-1-1 0-11"/><circle cx="10" cy="-9" r="1.9"/></g>
  <g id="base">
    <ellipse fill="#523c261d" cx="114" cy="153" rx="66" ry="10"/>
    <ellipse fill="#523c2615" cx="110" cy="152" rx="43" ry="7"/>
    <use href="#spark" transform="translate(42 58)"/>
    <use href="#spark" transform="translate(172 114) scale(.75)"/>
  </g>
  <g id="ice">
    <rect width="25" height="20" x="-12" y="-10" rx="5" fill="#ffffff56" stroke="#fff9e9ac" stroke-width="1.4"/>
    <path d="M-9 -1v-3q0-3 3-3h7" fill="none" stroke="#fff9e9" stroke-width="2.5" stroke-linecap="round"/>
  </g>
  <g id="cubes">
    <use href="#ice" transform="translate(85 60) rotate(21)"/>
    <use href="#ice" transform="translate(111 47) rotate(-22)"/>
    <use href="#ice" transform="translate(132 57) rotate(-9)"/>
    <use href="#ice" transform="translate(107 73) rotate(-19)"/>
  </g>
  <path id="cup" d="M64 44Q65 33 110 33T156 44L145 140Q143 154 110 154T75 140Z"/>
  <clipPath id="inside"><use href="#cup"/></clipPath>
  <g id="glass">
    <use href="#cup" fill="none" stroke="#594333" stroke-width="2.2"/>
    <path d="M65 43q39 17 90 0m-79 94q31 15 68 0" stroke="#fff9e4" stroke-width="3" fill="none" opacity=".7"/>
    <path d="M73 55l6 56m1 8 1 8m65-67-8 73" stroke="#fffcf3" stroke-width="5" stroke-linecap="round" fill="none" opacity=".55"/>
    <g transform="translate(91 78) scale(.69)"><use href="#logo"/></g>
  </g>
  <g id="straw" fill="none" stroke-linecap="round">
    <path d="M126 51 144 15" stroke="#534531" stroke-width="10"/>
    <path d="M126 51 144 15" stroke="#f4eee2" stroke-width="6"/>
    <path d="M126 51 144 15" stroke="#418176" stroke-width="6" stroke-dasharray="5 10" stroke-linecap="butt"/>
  </g>
  <linearGradient id="black" x2="0" y2="1"><stop stop-color="#db863c"/><stop offset=".48" stop-color="#8b431e"/><stop offset="1" stop-color="#3d211a"/></linearGradient>
  <linearGradient id="matcha" x2="0" y2="1"><stop stop-color="#527433"/><stop offset=".49" stop-color="#98b754"/><stop offset=".77" stop-color="#eedda3"/><stop offset="1" stop-color="#fff7d8"/></linearGradient>
  <linearGradient id="red" x2="0" y2="1"><stop stop-color="#fff5de"/><stop offset=".47" stop-color="#faccc0"/><stop offset="1" stop-color="#d04a49"/></linearGradient>
  <linearGradient id="lemon" x2="0" y2="1"><stop stop-color="#ffe589"/><stop offset=".56" stop-color="#faae37"/><stop offset="1" stop-color="#c75b12"/></linearGradient>
  <g id="coffee">
    <use href="#base"/><use href="#cup" fill="url(#black)"/><use href="#straw"/>
    <ellipse cx="110" cy="44" rx="45" ry="10" fill="#8a461f"/>
    <use href="#cubes"/>
    <path d="M85 129l1 3m44-62 1 3m-44 8 1 2m43 42v3" stroke="#df9351" stroke-width="3" stroke-linecap="round"/>
    <use href="#glass"/>
    <g fill="#875335" stroke="#4b3324" stroke-width="2"><ellipse cx="52" cy="142" rx="10" ry="6" transform="rotate(-30 52 142)"/><path d="m44 147 16-10"/><ellipse cx="66" cy="152" rx="8" ry="5"/><path d="m59 152h14"/></g>
  </g>
  <g id="green">
    <use href="#base"/><use href="#cup" fill="url(#matcha)"/>
    <path d="M75 98q10-18 20 11t24-1 29-2l-5 32q-31 12-64 0" fill="#fffbe388"/>
    <use href="#straw"/><ellipse cx="110" cy="44" rx="45" ry="10" fill="#6a8d40"/><use href="#cubes"/>
    <use href="#glass"/>
    <g fill="#648841" stroke="#385331" stroke-width="2"><path d="M145 149q4-27 36-27-6 29-36 27Zm-1 1q-9-22 6-34 10 18-6 34Z"/><path d="m141 152 32-24"/></g>
  </g>
  <g id="slice" stroke="#fff7d6" stroke-width="2">
    <circle r="25" fill="#ffca32" stroke="#a16124"/><circle r="21" fill="#ffdc63" stroke-width="3"/>
    <path d="M0-21v42M-21 0h42M-15-15l30 30M-15 15l30-30"/><circle r="3" fill="white"/>
  </g>
  <g id="tea">
    <use href="#base"/><use href="#cup" fill="url(#lemon)"/>
    <ellipse cx="110" cy="45" rx="45" ry="10" fill="#f4a530"/>
    <use href="#cubes"/><g clip-path="url(#inside)"><use href="#slice" transform="translate(131 114) rotate(18)"/></g>
    <use href="#glass"/><use href="#slice" transform="translate(144 41) scale(.9) rotate(15)"/>
    <path d="M106 48q-8-24-29-23 3 20 29 23Zm1 1q-14-26 5-33 15 18-5 33Z" fill="#719642" stroke="#415531" stroke-width="2"/>
  </g>
  <g id="berry">
    <use href="#base"/><use href="#cup" fill="url(#red)"/>
    <path d="M75 118q10 18 21 7t17 2 15-8 18 0l-3 21q-27 12-65 0Z" fill="#cf3544" opacity=".65"/>
    <use href="#straw"/><ellipse cx="110" cy="44" rx="45" ry="10" fill="#ffefd8"/>
    <use href="#cubes"/><use href="#glass"/>
    <g transform="translate(87 38) rotate(20)" stroke-width="2">
      <path d="M-18-1C-18-18 18-18 18-1Q15 18 0 22-13 18-18-1Z" fill="#e7605d" stroke="#883838"/>
      <path d="M0-7q-5-15-12-13l4 10-12 3 15 2 5 6 5-8 12-2-10-4 4-8Z" stroke="#456338" fill="#749d54"/>
      <path d="M-10 1v3M0 7v3M9 0v3M-5 11v2M5 10v3" stroke="#ffdfad"/>
    </g>
    <path d="m82 129 4 2m45-9 4 2m-29 10 6-3m13 5 3 1" stroke="#fcafa6" stroke-width="3" stroke-linecap="round"/>
  </g>
  <g id="mug" stroke="#594333" stroke-width="2.3">
    <ellipse cx="108" cy="141" rx="79" ry="15" fill="#fff5dc"/>
    <ellipse cx="108" cy="139" rx="57" ry="9" fill="#c5a989" stroke="none"/>
    <path d="M150 76c55-14 52 49-11 48l4-12c43-3 43-36 7-25Z" fill="currentColor"/>
    <path d="M50 72q4 71 56 71t56-71Z" fill="currentColor"/>
    <path d="M62 93q4 19 16 25" fill="none" stroke="#fff9dc" stroke-width="5" stroke-linecap="round" opacity=".75"/>
    <ellipse cx="106" cy="73" rx="56" ry="18" fill="#fff5dc"/>
    <ellipse cx="106" cy="75" rx="48" ry="13.5" fill="#a75529" stroke="none"/>
    <path d="M95 44c-11-14 10-14 1-29m21 32c-7-12 8-13 2-24" fill="none" stroke="#fffcf5" stroke-width="4" stroke-linecap="round"/>
  </g>
  <g id="latte">
    <use href="#base"/><use href="#mug" color="#f4cb77"/>
    <ellipse cx="106" cy="75" rx="46" ry="13" fill="#bb7442"/>
    <path fill="#fff3d8" d="M107 86Q73 80 73 72q3-4 9-3-1 7 20 12Q78 69 92 67q4 6 12 9-13-13 2-11 12-2 1 11 9-3 12-9 14 2-10 14 21-5 20-12 6-1 9 3-2 9-31 14Z"/>
    <path d="M105 71v16" stroke="#fff3d8" stroke-width="2"/>
    <path d="M93 117a13 13 0 0 1 26 0M90 122h32" fill="#c46f35" stroke="#a95b2d" stroke-width="2.2"/>
  </g>
  <g id="cocoa">
    <use href="#base"/><use href="#mug" color="#78aaa1"/>
    <ellipse cx="106" cy="75" rx="48" ry="13.5" fill="#653521"/>
    <path d="M71 74q-6-8 12-15-5-11 14-16 12-4 11-14 14 7 13 19 15 2 11 12 16 4 10 15Q109 88 71 74Z" fill="#fff7e6" stroke="#654431" stroke-width="2.2"/>
    <path d="M80 61q29 2 44-11M91 74q21-1 37-11" stroke="#e7c595" stroke-width="4" stroke-linecap="round" fill="none"/>
    <path d="m78 69 5-4m20 4 4-3m7 8 2-4m10-17 2 3m-29-6 6-3m24 24 6 2" stroke="#7a4937" stroke-width="3" stroke-linecap="round"/>
    <path d="M105 123C69 105 99 96 105 109 115 96 140 105 105 123Z" fill="#fff3d8"/>
  </g>
</defs>
</svg>
<header>
  <div class="wrap">
    <div class="brand row">
      <svg class="logo" viewBox="0 0 56 56" aria-hidden="true"><use href="#logo"/></svg>
      <div>日和咖啡<small>HIYORI COFFEE</small></div>
    </div>
    <nav aria-label="工作区">
      <button id="toDesk" aria-pressed="true"><svg class="icon" viewBox="0 0 24 24"><use href="#store"/></svg>点单台</button>
      <button id="toBoard" aria-pressed="false"><svg class="icon" viewBox="0 0 24 24"><use href="#boardIcon"/></svg>订单看板<span id="count" class="count">0</span></button>
    </nav>
    <div class="connection row" id="connection"><i id="light"></i><span id="health">连接中</span><time id="clock"></time></div>
  </div>
</header>
<main class="wrap">
  <div id="notice" role="alert" hidden>暂时无法同步订单，请检查服务。<button id="retry">重试</button></div>
  <section id="desk">
    <div>
      <div class="heading row spread">
        <h1>饮品菜单</h1>
        <div class="tabs row" aria-label="筛选饮品">
          <button data-kind="all" aria-pressed="true">全部</button>
          <button data-kind="coffee" aria-pressed="false">咖啡</button>
          <button data-kind="other" aria-pressed="false">非咖啡</button>
        </div>
      </div>
      <div id="menu"></div>
    </div>
    <form class="receipt" id="receipt">
      <div class="title row spread">
        <h2 class="row"><svg class="icon" viewBox="0 0 24 24"><use href="#bag"/></svg>当前订单</h2>
        <button type="button" class="quiet" id="clear" disabled>清空</button>
      </div>
      <div id="empty">
        <svg viewBox="0 0 140 111" aria-hidden="true">
          <ellipse cx="70" cy="99" rx="56" ry="7" fill="#eaeadd"/>
          <g stroke="#6e826c" stroke-width="2.2" stroke-linejoin="round" stroke-linecap="round">
            <path d="M63 35C63 2 93 2 93 35" fill="none"/>
            <path d="m31 32 71-5 6 66-74 7Z" fill="#f4e5c6"/>
            <path d="m92 28 5 65 11 0-6-66Z" fill="#dfc498"/>
            <path d="M50 40C45 4 80 4 78 38M17 46l-7-2m13-8-5-5m94-12 6-6m-3 16 10-2" fill="none"/>
          </g>
          <use href="#logo" transform="translate(46 50) rotate(-4) scale(.68)"/>
        </svg>
        <p>选择饮品，开始点单</p>
      </div>
      <div id="lines" hidden></div>
      <input id="customer" autocomplete="off" maxlength="20" placeholder="取餐名（选填）" aria-label="取餐名">
      <div class="total row spread"><div>合计<span id="cups">0 杯</span></div><strong class="money" id="amount">¥0.00</strong></div>
      <button class="primary" id="place" disabled>提交订单</button>
    </form>
    <button class="primary" id="jump" hidden></button>
  </section>
  <section id="board" hidden>
    <div class="heading row spread">
      <h1>订单看板</h1>
      <button class="quiet" id="refresh">刷新订单</button>
    </div>
    <div class="lanes" id="lanes"></div>
  </section>
  <div id="toast" role="status" hidden></div>
</main>
<script>
const byId = id => document.getElementById(id);
const money = cents => '¥' + (cents / 100).toFixed(2);
const icon = id => '<svg aria-hidden="true" class="icon" viewBox="0 0 24 24"><use href="#' + id + '"/></svg>';
function element(tag, text, cls) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  if (cls) node.className = cls;
  return node;
}
const artwork = {
  coffee: ['#ecdfc8','coffee'], latte: ['#f5e7bd','latte'], matcha: ['#dde8ca','green'],
  tea: ['#fae6b4','tea'], berry: ['#f5dcd6','berry'], cocoa: ['#d8e8e4','cocoa']
};
const stages = [
  ['waiting','待制作','开始制作','making'],
  ['making','制作中','制作完成','ready'],
  ['ready','待取餐','确认取餐','done']
];
let menu = [], orders = [], previous = '', pending = false, revision = 0;
let toastTimer, formVisible = false;
const cart = new Map();
function toast(message) {
  clearTimeout(toastTimer);
  byId('toast').textContent = message;
  byId('toast').hidden = false;
  toastTimer = setTimeout(() => byId('toast').hidden = true, 3100);
}
function showBoard(board) {
  byId('desk').hidden = board;
  byId('board').hidden = !board;
  byId('toDesk').setAttribute('aria-pressed', String(!board));
  byId('toBoard').setAttribute('aria-pressed', String(board));
  window.scrollTo(0,0);
  if (board) sync();
}
function renderMenu() {
  const root = byId('menu');
  root.replaceChildren();
  for (const drink of menu) {
    const card = element('button', undefined, 'drink');
    const [tint, symbol] = artwork[drink.sku];
    card.dataset.sku = drink.sku;
    card.dataset.family = ['coffee','latte'].includes(drink.sku) ? 'coffee' : 'other';
    card.setAttribute('aria-label', '添加' + drink.name + ' ' + money(drink.cents));
    card.style.setProperty('--tint', tint);
    card.innerHTML = '<span class="picture"><svg class="illustration" aria-hidden="true" viewBox="0 0 220 178"><use href="#' + symbol + '"/></svg></span>'
      + '<span class="details row spread"><span><b></b><span class="money"></span></span><span class="plus">'
      + icon('add') + '</span></span><span class="badge" hidden></span>';
    card.querySelector('b').textContent = drink.name;
    card.querySelector('.money').textContent = money(drink.cents);
    card.onclick = () => change(drink.sku, 1);
    root.append(card);
  }
  filter(byId('desk').querySelector('.tabs [aria-pressed=true]'));
}
function filter(button) {
  for (const tab of document.querySelectorAll('[data-kind]')) tab.setAttribute('aria-pressed', String(tab === button));
  for (const card of byId('menu').children) {
    card.hidden = button.dataset.kind !== 'all' && card.dataset.family !== button.dataset.kind;
  }
}
function change(sku, delta) {
  if (pending) return;
  const n = (cart.get(sku) || 0) + delta;
  if (n > 99) return toast('每种饮品最多 99 杯');
  if (n > 0) cart.set(sku, n);
  else cart.delete(sku);
  renderCart();
}
function renderCart() {
  let sum = 0, cups = 0;
  const lines = byId('lines');
  lines.replaceChildren();
  byId('empty').hidden = !!cart.size;
  lines.hidden = !cart.size;
  for (const card of byId('menu').children) {
    const n = cart.get(card.dataset.sku) || 0;
    const badge = card.querySelector('.badge');
    badge.textContent = n;
    badge.hidden = !n;
    card.classList.toggle('chosen', n > 0);
    card.disabled = pending;
  }
  for (const [sku, quantity] of cart) {
    const drink = menu.find(d => d.sku === sku);
    const line = element('div', undefined, 'line row');
    const step = element('div', undefined, 'step row');
    function adjust(delta) {
      const button = element('button');
      button.type = 'button';
      button.disabled = pending;
      button.setAttribute('aria-label', (delta < 0 ? '减少' : '增加') + drink.name);
      button.innerHTML = icon(delta < 0 ? 'minus' : 'add');
      button.onclick = () => change(sku, delta);
      return button;
    }
    step.append(adjust(-1), element('span', quantity), adjust(1));
    line.append(element('b',drink.name), step, element('strong', money(drink.cents * quantity),'money'));
    lines.append(line);
    sum += drink.cents * quantity;
    cups += quantity;
  }
  byId('cups').textContent = cups + ' 杯';
  byId('amount').textContent = money(sum);
  byId('place').disabled = byId('clear').disabled = !cups || pending;
  byId('customer').disabled = pending;
  byId('place').innerHTML = pending ? '提交中…' : '提交订单' + icon('arrow');
  byId('jump').textContent = '查看订单  ·  ' + cups + ' 杯  ' + money(sum);
  byId('jump').hidden = !cups || formVisible;
}
function number(id) { return '#' + String(id).padStart(3,'0'); }
function renderBoard() {
  const lanes = byId('lanes');
  byId('count').textContent = orders.length;
  lanes.replaceChildren();
  for (const [key,title,label,next] of stages) {
    const list = orders.filter(t => t.status === key);
    const lane = element('section', undefined, 'lane');
    const heading = element('h2',title);
    heading.append(element('span',list.length));
    lane.append(heading);
    if (!list.length) lane.append(element('p','暂无订单','blank'));
    for (const ticket of list) {
      const article = element('article', undefined, 'ticket');
      const name = number(ticket.id) + '  ' + ticket.name;
      const items = element('div', undefined, 'list');
      for (const item of ticket.items) {
        const row = element('p', menu.find(d => d.sku === item.sku).name);
        row.prepend(element('span','× ' + item.quantity));
        items.append(row);
      }
      const actions = element('div',undefined,'row');
      if (key === 'waiting') {
        const cancel = element('button','取消','quiet');
        cancel.onclick = () => {
          if (confirm('取消订单 ' + number(ticket.id) + '？')) update(ticket.id, null);
        };
        actions.append(cancel);
      }
      const action = element('button',label,'primary');
      action.onclick = () => update(ticket.id, next);
      actions.append(action);
      article.append(element('h3',name),items,element('b',money(ticket.total),'money'),actions);
      lane.append(article);
    }
    lanes.append(lane);
  }
}
async function request(path, method = 'GET', body) {
  const resp = await fetch('/v1/' + path, {method, cache:'no-store',
    headers: body ? {'Content-Type':'application/json'} : {}, body: body && JSON.stringify(body)});
  const result = await resp.json();
  if (!resp.ok) throw new Error(result.error);
  return result;
}
function connection(online) {
  byId('connection').classList.toggle('online', online);
  byId('health').textContent = online ? '营业中' : '连接中断';
  byId('notice').hidden = online;
}
async function sync() {
  if (pending) return;
  const mark = ++revision;
  try {
    if (!menu.length) {
      const loaded = await request('menu');
      if (mark !== revision) return;
      menu = loaded;
      renderMenu();
      renderCart();
    }
    const loaded = await request('orders');
    if (mark !== revision) return;
    const signature = JSON.stringify(loaded);
    if (signature !== previous) {
      orders = loaded;
      renderBoard();
      previous = signature;
    }
    connection(true);
  } catch {
    if (mark === revision) connection(false);
  }
}
async function update(id, status) {
  if (pending) return;
  pending = true;
  ++revision;
  renderCart();
  for (const b of byId('lanes').querySelectorAll('button')) b.disabled = true;
  try {
    if (id === undefined) {
      const items = Array.from(cart, ([sku, quantity]) => ({sku,quantity}));
      const ticket = await request('orders','POST',{name:byId('customer').value,items});
      cart.clear();
      byId('customer').value = '';
      showBoard(true);
      toast('已接单  ' + number(ticket.id) + '  ·  ' + money(ticket.total));
    } else {
      if (status) await request('orders/' + id, 'PATCH', {status});
      else await request('orders/' + id, 'DELETE');
      toast(number(id) + (status === 'done' ? ' 已取餐' : status ? ' 已更新' : ' 已取消'));
    }
  } catch (e) {
    const messages = {queue_full:'订单已满，请先处理排队订单', invalid_transition:'订单状态已变更，已刷新看板',
      order_not_found:'订单已结束', invalid_name:'取餐名过长', invalid_quantity:'请检查杯数'};
    toast(messages[e.message] || '请求未确认，请先查看订单看板');
  } finally {
    pending = false;
    renderCart();
    for (const b of byId('lanes').querySelectorAll('button')) b.disabled = false;
    await sync();
  }
}
byId('receipt').onsubmit = e => { e.preventDefault(); if (cart.size) update(); };
byId('clear').onclick = () => { cart.clear(); byId('customer').value = ''; renderCart(); };
byId('toBoard').onclick = () => showBoard(true);
byId('toDesk').onclick = () => showBoard(false);
byId('refresh').onclick = byId('retry').onclick = sync;
byId('jump').onclick = () => byId('receipt').scrollIntoView({block:'start'});
new IntersectionObserver(([entry]) => {
  formVisible = entry.isIntersecting;
  byId('jump').hidden = !cart.size || formVisible;
}).observe(byId('place'));
for (const tab of document.querySelectorAll('[data-kind]')) tab.onclick = () => filter(tab);
const clock = () => byId('clock').textContent = new Date().toTimeString().slice(0,5);
clock();
setInterval(clock, 10000);
sync();
setInterval(() => { if (!document.hidden) sync(); }, 3000);
document.addEventListener('visibilitychange', () => { if (!document.hidden) sync(); });
</script>
</body>
</html>
"""
