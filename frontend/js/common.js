// 공통: ajax 래퍼, 로그인 확인, 헤더 렌더링, 유틸
var BOARDS = { NOTICE: '공지사항', FREE: '자유게시판', QUESTION: '질문게시판' };
var App = { user: null };

function api(method, url, data, base) {
  return $.ajax({
    url: (base === undefined ? CONFIG.API_BASE : base) + url,
    method: method,
    contentType: 'application/json; charset=UTF-8',
    dataType: 'json',
    data: data === undefined ? undefined : JSON.stringify(data)
  });
}
function authApi(method, url, data) { return api(method, url, data, CONFIG.AUTH_BASE); }

function errMsg(xhr) {
  if (xhr.responseJSON && xhr.responseJSON.message) return xhr.responseJSON.message;
  return xhr.status === 0 ? '서버에 연결할 수 없습니다.' : '오류가 발생했습니다.';
}

function esc(s) { return $('<div>').text(s == null ? '' : s).html(); }
function pad(n) { return n < 10 ? '0' + n : '' + n; }
function ymd(d) { return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); }
function fmtDateTime(s) { return s ? s.replace('T', ' ').substring(0, 16) : ''; }
function fmtDate(s) { return s ? s.substring(0, 10) : ''; }
function qs(name) { return new URLSearchParams(location.search).get(name); }

function goLogin() { location.href = 'login.html'; }

// API 호출 중 401 이 오면 로그인 창으로 이동
$(document).ajaxError(function (e, xhr) {
  if (xhr.status === 401 && !/login\.html/.test(location.pathname)) goLogin();
});

function renderHeader(active) {
  var nav = '';
  $.each(BOARDS, function (k, v) {
    nav += '<a href="board.html?board=' + k + '" class="' + (active === k ? 'active' : '') + '">' + v + '</a>';
  });
  nav += '<a href="calendar.html" class="' + (active === 'CAL' ? 'active' : '') + '">일정</a>';
  $('body').prepend(
    '<header class="top"><div class="inner"><a class="logo" href="index.html">Simple Community</a>' +
    '<nav>' + nav + '</nav>' +
    '<div class="user">' + esc(App.user.nickname) + (App.user.role === 'ADMIN' ? ' (관리자)' : '') +
    ' <a class="btn small" href="profile.html">내 정보</a>' +
    '<button class="btn small" id="logoutBtn">로그아웃</button></div></div></header>');
  $('#logoutBtn').on('click', function () {
    authApi('POST', '/auth/logout').always(goLogin);
  });
}

// 로그인 확인 후 콜백을 실행한다. 만약 로그인이 되어있지 않다면 로그인 페이지로 이동한다.
function requireLogin(active, callback) {
  authApi('GET', '/auth/me').done(function (user) {
    App.user = user;
    renderHeader(active);
    $('body').removeClass('hidden-until-auth');
    callback();
  }).fail(goLogin);
}

function renderPager($el, pageInfo, onClick) {
  var html = '';
  for (var i = 0; i < pageInfo.totalPages; i++) {
    html += '<button class="' + (i === pageInfo.page ? 'cur' : '') + '" data-p="' + i + '">' + (i + 1) + '</button>';
  }
  $el.html(html).off('click').on('click', 'button', function () { onClick(+$(this).data('p')); });
}
