<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, viewport-fit=cover" />
<meta name="theme-color" content="__ACCENT__" />
<title>__APP_NAME__</title>
<link rel="stylesheet" href="style.css" />
<script src="config.js"></script>
<script src="hell.js"></script>
</head>
<body>
<div id="app">
  <header id="topbar">
    <div id="brand"><span id="brandDot"></span><span id="appTitle">__APP_NAME__</span></div>
    <button id="aboutBtn" class="icon-btn" aria-label="حول">؟</button>
  </header>
  <main id="screen"></main>
  <nav id="tabbar"></nav>
</div>
__MODULE_SCRIPTS__
<script>Hell.start();</script>
</body>
</html>
