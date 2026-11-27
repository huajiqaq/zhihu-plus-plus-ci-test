// ==UserScript==
// @name              Zhihu++ 浏览器桥
// @name:en           Zhihu++ Browser Bridge
// @namespace         https://github.com/zly2006/zhihu-plus-plus
// @version           1.0.0
// @description       Sign in to local or GitHub Pages Zhihu++, read public content and complete Zhihu verification manually. History access is granted separately.
// @description:zh-CN 为本机或 GitHub Pages 上的 Zhihu++ 登录、读取公开内容并手动完成知乎验证。浏览历史单独授权。
// @license           AGPL-3.0-only
// @homepageURL       https://github.com/zly2006/zhihu-plus-plus
// @supportURL        https://github.com/zly2006/zhihu-plus-plus/issues
// @downloadURL       https://zly2006.github.io/zhihu-plus-plus/zhihu-web-bridge.user.js
// @updateURL         https://zly2006.github.io/zhihu-plus-plus/zhihu-web-bridge.user.js
// @match             http://127.0.0.1/*
// @match             https://zly2006.github.io/zhihu-plus-plus/*
// @match             https://www.zhihu.com/signin
// @noframes
// @run-at            document-start
// @sandbox           DOM
// @grant             GM_info
// @grant             GM_registerMenuCommand
// @grant             GM_xmlhttpRequest
// @grant             GM_cookie
// @connect           www.zhihu.com
// @connect           api.zhihu.com
// ==/UserScript==

/*
 * Zhihu++ - Free & Ad-Free Zhihu client for all platforms.
 * Copyright (C) 2024-2026, zly2006 <i@zly2006.me>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation (version 3 only).
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

(() => {
    'use strict';
    const entryPage = new URL(location.href);
    const trustedPage = () => {
        const page = new URL(location.href);
        return window.top === window && !page.username && !page.password &&
            page.origin === entryPage.origin && page.pathname === entryPage.pathname &&
            ((page.origin === 'http://127.0.0.1:8080' && ['/', '/index.html'].includes(page.pathname)) ||
                (page.origin === 'https://zly2006.github.io' && ['/zhihu-plus-plus/', '/zhihu-plus-plus/index.html'].includes(page.pathname)));
    };
    if (!trustedPage()) return;
    const site = entryPage.origin + entryPage.pathname;

    const WWW = 'https://www.zhihu.com';
    const ME = `${WWW}/api/v4/me`;
    const VERIFY = `${WWW}/api/v4/anticrawl/new_captcha_appeal`;
    const FORWARD = 'https://api.zhihu.com/unify-consumption/forward/list';
    const HISTORY = 'https://api.zhihu.com/unify-consumption/read_history';
    const HISTORY_SELF = 'https://api.zhihu.com/people/self';
    const TAG = 'zhihu++/read/1';
    const MAX_BODY = 4 * 1024 * 1024;
    const controls = /[\x00-\x1f\x7f-\x9f]/u;
    const numberId = /^[1-9][0-9]{0,18}$/u;
    const pageNumber = /^(0|[1-9][0-9]{0,6})$/u;
    const cursor = /^[A-Za-z0-9_+.\/=:,-]{0,512}$/u;
    const pageLimit = /^(?:[1-9]|[1-4][0-9]|50)$/u;
    const feedInclude = 'data[*].content,excerpt,headline,target.author.badge_v2';
    const commentInclude = [feedInclude, 'data[*].content,excerpt,headline'];
    const includes = {
        answer: '.settings,content,editable_content,paid_info,can_comment,excerpt,thanks_count,voteup_count,comment_count,visited_count,attachment,reaction,ip_info,pagination_info,endorsements,question.topics,question.author,reaction.relation.voting,author.badge_v2,settings.table_of_contents.enabled',
        article: 'content,topics,paid_info,can_comment,excerpt,thanks_count,voteup_count,comment_count,visited_count,relationship,ip_info,relationship.vote,author.badge_v2',
        question: 'read_count,visit_count,answer_count,voteup_count,comment_count,follower_count,detail,excerpt,author,relationship.is_following,topics',
        pin: 'topics',
    };
    function check(ok) {
        if (!ok) throw new Error('denied');
    }
    const userActivated = () => navigator.userActivation?.isActive === true;
    const chooseText = (en, zh) => menuLanguage ? zh : en;

    // 缺少管理器信息不能证明安全支持 manual redirect，也不能使诊断监听器安装失败。
    const manager = typeof GM_info === 'object' && GM_info !== null ? GM_info : null;
    const managerVersion = typeof manager?.version === 'string'
        ? /^(\d+)\.(\d+)(?:\.\d+)*(?:[-+ ][A-Za-z0-9][A-Za-z0-9.+ -]*)?$/u.exec(manager.version.trim())
        : null;
    const readIssue = !manager ? 'manager-info-missing'
        : manager.scriptHandler !== 'Tampermonkey' ? 'manager-unsupported'
        : !managerVersion ? 'manager-version-unknown'
        : (+managerVersion[1] < 5 || (+managerVersion[1] === 5 && +managerVersion[2] < 4)) ? 'redirect-unsupported'
        : typeof GM_xmlhttpRequest !== 'function' ? 'request-api-missing'
        : null;
    const cookieIssue = typeof GM_cookie === 'undefined' ||
        ['list', 'set', 'delete'].some(method => typeof GM_cookie?.[method] !== 'function') ? 'cookie-api-missing'
        : typeof navigator.locks?.request !== 'function' ? 'web-locks-missing'
        : typeof globalThis.crypto?.randomUUID !== 'function' ? 'secure-random-missing'
        : null;
    function bridgeStatus() {
        return {
            version: '1.0.0',
            capabilities: {read: readIssue === null, cookie: cookieIssue === null, readIssue, cookieIssue},
            permission: {profile: profileChecking ? 'checking' : profileAllowed ? 'granted' : 'denied'},
        };
    }
    function notifyPermission() {
        window.dispatchEvent(new Event('zhihu++/permission/changed/1'));
    }

    // 只保留官方验证路径和会话参数，不接受 challenge 的外跳地址或页面提供的 URL。
    function verificationUrl(raw) {
        if (typeof raw !== 'string' || !raw || raw.length > 2048 || /[\s\x5c]/u.test(raw) || controls.test(raw)) return null;
        let url;
        try { url = new URL(raw, WWW); } catch { return null; }
        if (url.origin !== WWW || url.username || url.password || url.hash ||
            !/^\/account\/(?:unhuman|risk_control)\/?$/u.test(url.pathname) || url.searchParams.get('need_login') === 'true') return null;
        const session = url.searchParams.getAll('session');
        if (session.length > 1 || (session.length && !/^[A-Za-z0-9_.~+/=-]{1,1024}$/u.test(session[0]))) return null;
        const clean = new URL(url.pathname, WWW);
        if (session.length) clean.searchParams.set('session', session[0]);
        return clean.href;
    }

    function challengeFromBody(status, raw) {
        if ((status !== 403 && status !== 200) || !raw.trimStart().startsWith('{')) return null;
        let error;
        try { error = JSON.parse(raw).error; } catch { return null; }
        if (!error || error.need_login === true || error.code === 40353 || error.name === 'need_login' || error.message === 'need_login') return null;
        if (typeof error.redirect === 'string') return verificationUrl(error.redirect);
        return error === 'unhuman' || error.code === 40352 || error.name === 'unhuman' || error.message === 'unhuman' ? `${WWW}/account/unhuman` : null;
    }
    function only(query, rules, required = []) {
        for (const [key, value] of query) {
            check(Object.hasOwn(rules, key));
            const rule = rules[key];
            check(rule instanceof RegExp ? rule.test(value) : rule.includes(value));
        }
        check(required.every(key => query.has(key)));
    }
    function parseQuery(raw) {
        check(typeof raw === 'string' && raw.length <= 4096 && !/[?#\\]/u.test(raw) && !controls.test(raw));
        const query = new URLSearchParams();
        if (!raw) return query;
        for (const part of raw.split('&')) {
            const equals = part.indexOf('=');
            check(equals > 0);
            const key = part.slice(0, equals);
            const value = decodeURIComponent(part.slice(equals + 1).replace(/\+/gu, ' '));
            check(/^[a-z_]+$/u.test(key) && !query.has(key) && !controls.test(value));
            query.append(key, value);
        }
        return query;
    }
    function destination(op, id, query) {
        const comment = /^(root|segments|segment)-(answer|article|question|pin)$/u.exec(op);
        if (comment) {
            check(typeof id === 'string' && numberId.test(id));
            const mode = comment[1];
            const type = comment[2];
            check(mode === 'root' || ['answer', 'article'].includes(type));
            const rules = {
                order_by: ['score', 'ts'],
                order: ['score'],
                limit: pageLimit,
                offset: cursor,
                cursor,
                include: commentInclude,
            };
            if (mode === 'segment') rules.segment_id = /^[A-Za-z0-9_-]{1,128}$/u;
            only(query, rules);
            if (mode === 'segment') check(query.has('segment_id') || query.has('cursor'));
            const suffix = mode === 'root' ? 'root_comment' : mode === 'segments' ? 'segment_comment' : 'segment/root_comment';
            return `${WWW}/api/v4/comment_v5/${type}s/${id}/${suffix}`;
        }
        if (['comment', 'childComments', 'pinV2', 'questionFeeds'].includes(op)) {
            check(typeof id === 'string' && numberId.test(id));
            if (op === 'pinV2') {
                only(query, {});
                return `https://api.zhihu.com/v2/pins/${id}`;
            }
            if (op === 'questionFeeds') {
                only(query, {limit: pageLimit, order: ['default', 'updated'], offset: pageNumber, cursor, include: [feedInclude]});
                return `${WWW}/api/v4/questions/${id}/feeds`;
            }
            only(query, op === 'comment' ? {} : {limit: pageLimit, offset: cursor, cursor, order_by: ['ts', 'score'], include: commentInclude});
            return `${WWW}/api/v4/comment_v5/comment/${id}${op === 'childComments' ? '/child_comment' : ''}`;
        }
        if (Object.hasOwn(includes, op)) {
            check(typeof id === 'string' && numberId.test(id));
            only(query, {include: [includes[op]]});
            return `${WWW}/api/v4/${op}s/${id}`;
        }
        check(id === '');
        switch (op) {
            case 'profile':
                only(query, {});
                return ME;
            case 'hotList':
                only(query, {limit: ['50'], mobile: ['true'], include: [feedInclude]}, ['limit', 'mobile']);
                return `${WWW}/api/v3/feed/topstory/hot-lists/total`;
            case 'recommend':
                only(query, {desktop: ['true'], limit: ['10', '15', '20'], offset: pageNumber, include: [feedInclude]}, ['desktop', 'limit']);
                return `${WWW}/api/v3/feed/topstory/recommend`;
            case 'homeFeed':
                only(query, {include: [feedInclude]});
                return 'https://api.zhihu.com/topstory/recommend';
            case 'history':
                only(query, {offset: pageNumber, limit: ['10', '50'], include: [feedInclude]}, ['offset', 'limit']);
                return HISTORY;
            case 'historySetting':
                only(query, {});
                return 'https://api.zhihu.com/read_history/total';
            case 'search':
                only(query, {
                    gk_version: ['gz-gaokao'], t: ['general', 'topic', 'people'], q: /^.{1,128}$/u,
                    correction: ['1'], offset: pageNumber, limit: ['20'], search_source: ['Normal', 'Filter'],
                    show_all_topics: ['0', '1'], include: ['data[*].highlight,object,type'],
                    vertical: ['answer', 'article', 'zvideo'], vertical_info: ['0,0,0,0,0,0,0,0,0,0,0,0'],
                    sort: ['created_time', 'upvoted_count'], time_interval: ['a_day', 'a_week', 'a_month', 'three_months', 'half_a_year', 'a_year'],
                }, ['q', 't']);
                return `${WWW}/api/v4/search_v3`;
            case 'forwardCount':
                only(query, {content_type: ['answer', 'article', 'pin'], content_token: numberId}, ['content_type', 'content_token']);
                return 'https://api.zhihu.com/unify-consumption/forward/count';
            case 'forwardList':
                only(query, {
                    content_type: ['answer', 'article', 'pin'], content_token: numberId,
                    cursor: /^[A-Za-z0-9_+/=-]{0,512}$/u, delivered_count: pageNumber,
                }, ['content_type', 'content_token']);
                return FORWARD;
            default: throw new Error('denied');
        }
    }

    function profileId(json) {
        check(json && typeof json === 'object' && !json.error);
        if (json.is_anonymous === true || /^0+$/u.test(String(json.id))) return null;
        check(typeof json.id === 'string' && /^[\w-]{1,128}$/u.test(json.id));
        return json.id;
    }
    function profileBody(json) {
        const id = profileId(json);
        if (id === null) return null;
        check(typeof json.name === 'string' && json.name.trim() && json.name.length <= 128 && !controls.test(json.name));
        const profile = {id, name: json.name};
        if (typeof json.url_token === 'string' && /^[\w-]{1,128}$/u.test(json.url_token)) profile.url_token = json.url_token;
        if (['people', 'organization'].includes(json.user_type)) profile.user_type = json.user_type;
        if (typeof json.avatar_url === 'string' && /^https:\/\/pic[1-4ax]\.zhimg\.com\/[\w./-]{1,512}$/u.test(json.avatar_url)) profile.avatar_url = json.avatar_url;
        return profile;
    }
    function publicBody(raw, op, id, query) {
        // 返回原文而非 JSON.stringify：不能让 JS Number 截断业务的 64 位 ID。
        const json = JSON.parse(raw, function (key, value) {
            const name = key.toLowerCase().replace(/[-_]/gu, '');
            // 已有公开 thumbnail 的 token 是图片标识，不是登录令牌；必须与同对象的图片 URL 对应。
            const imageToken = key === 'token' && typeof value === 'string' && /^v2-[a-f0-9]{32}$/u.test(value) && this.type === 'image' &&
                typeof this.url === 'string' && /^https:\/\/pic[1-4ax]\.zhimg\.com\//u.test(this.url) && new URL(this.url).pathname.includes(value);
            check(!/cookie|authorization|password|secret|credential/u.test(name) &&
                !['headers', 'requestheaders', 'responseheaders', 'session', 'sessionid', 'xsrf', 'csrf', 'zc0', 'dc0'].includes(name) &&
                (!name.endsWith('token') || ['urltoken', 'contenttoken', 'questiontoken'].includes(name) || imageToken));
            return value;
        });
        check(json && typeof json === 'object' && !Array.isArray(json) && !json.error);
        if (json.paging) {
            const prefix = destination(op, id, query);
            for (const link of [json.paging.next, json.paging.previous, json.paging.prev]) {
                if (link === '' || link == null) continue;
                check(typeof link === 'string' && link.startsWith(prefix + '?'));
                const next = parseQuery(link.slice(prefix.length + 1));
                destination(op, id, next);
                for (const key of ['q', 't', 'segment_id', 'content_type', 'content_token']) {
                    if (next.has(key)) check(next.get(key) === query.get(key));
                }
            }
        }
        if (op === 'forwardCount') {
            check(json.data && typeof json.data.is_show_tab === 'boolean' &&
                Number.isSafeInteger(json.data.count) && json.data.count >= 0);
        }
        if (op === 'forwardList') {
            check(Array.isArray(json.data) && json.paging && typeof json.paging.is_end === 'boolean');
            for (const link of [json.paging.next, json.paging.previous]) {
                if (link === '' || link == null) continue;
                check(typeof link === 'string' && link.startsWith(FORWARD + '?'));
                const page = parseQuery(link.slice(FORWARD.length + 1));
                destination(op, '', page);
                check(['content_type', 'content_token'].every(key => page.get(key) === query.get(key)));
            }
        }
        return raw;
    }

    function historyBody(raw, query) {
        const json = JSON.parse(publicBody(raw, 'history', '', query));
        check(Array.isArray(json.data) && json.paging && typeof json.paging.is_end === 'boolean');
        const text = value => typeof value === 'string' ? value : '';
        const image = value => typeof value === 'string' && /^https:\/\/pic[1-4ax]\.zhimg\.com\/[\w./-]{1,512}$/u.test(value) ? value : '';
        const action = value => {
            const url = text(value?.url);
            check(/^zhihu:\/\/(?:answers|articles|questions|pins|zvideo)\/[1-9][0-9]{0,18}$/u.test(url) ||
                /^https:\/\/www\.zhihu\.com\/(?:question\/[1-9][0-9]{0,18}(?:\/answer\/[1-9][0-9]{0,18})?|pin\/[1-9][0-9]{0,18}|zvideo\/[1-9][0-9]{0,18})$/u.test(url) ||
                /^https:\/\/zhuanlan\.zhihu\.com\/p\/[1-9][0-9]{0,18}$/u.test(url));
            return {type: text(value.type), url};
        };
        const data = json.data.map(item => {
            const d = item.data, extra = d?.extra;
            check(d && extra && typeof extra.content_token === 'string' && numberId.test(extra.content_token) &&
                ['answer', 'article', 'question', 'pin', 'zvideo'].includes(extra.content_type) &&
                Number.isSafeInteger(extra.read_time) && extra.read_time >= 0);
            return {
                card_type: text(item.card_type),
                data: {
                    header: {
                        icon: image(d.header?.icon),
                        title: text(d.header?.title),
                        badges: (d.header?.badges || []).map(image).filter(Boolean),
                    },
                    content: {
                        author_name: text(d.content?.author_name),
                        summary: text(d.content?.summary),
                        cover_image: image(d.content?.cover_image),
                    },
                    action: action(d.action),
                    extra: {
                        content_token: extra.content_token,
                        content_type: extra.content_type,
                        read_time: extra.read_time,
                        question_token: typeof extra.question_token === 'string' && numberId.test(extra.question_token)
                            ? extra.question_token : '',
                    },
                    matrix: (d.matrix || []).map(it => ({type: text(it.type), data: {text: text(it.data?.text)}})),
                },
            };
        });
        return JSON.stringify({
            data,
            paging: {
                is_end: json.paging.is_end,
                is_start: json.paging.is_start === true,
                next: json.paging.next || '',
            },
        });
    }

    const active = new Set();
    let profileAllowed = false, profileChecking = false;
    const gestures = new Map();
    let verifiedId = null, historyOwner = null;
    let challenge = null;
    function recordChallenge(url) {
        challenge = {url, owner: verifiedId, opened: false, checking: null};
        resetBrowserQr();
    }
    window.addEventListener('zhihu++/verification/open/1', event => {
        if (!trustedPage() || !userActivated() || !event.cancelable || !challenge || challenge.owner !== verifiedId) return;
        let popup;
        try {
            popup = window.open('about:blank', '_blank');
            if (!popup || popup.closed) return;
            popup.opener = null;
            if (popup.opener !== null) { popup.close(); return; }
            popup.location.replace(challenge.url);
            challenge.opened = true;
            event.preventDefault();
        } catch { popup?.close(); }
    });
    function revokeHistory(kind) {
        historyOwner = null;
        for (const request of active) if (request.history) request.stop(kind);
    }
    function rememberProfile(id) {
        if (verifiedId !== id) challenge = null;
        verifiedId = id;
        if (historyOwner !== null && historyOwner !== id) revokeHistory('expired');
    }
    function revoke() {
        profileAllowed = false;
        verifiedId = null;
        challenge = null;
        gestures.clear();
        resetBrowserQr(true);
        revokeHistory('denied');
        for (const request of active) if (request.profile) request.stop('denied');
        notifyPermission();
    }
    const QR_NEW = `${WWW}/api/v3/account/api/login/qrcode`;
    const QR_SIGNIN = `${WWW}/signin`;
    const qrPart = /^[A-Za-z0-9_-]{1,256}$/u;
    const qrDisplay = /^https:\/\/www\.zhihu\.com\/account\/scan\/login\/([A-Za-z0-9_-]{1,256})$/u;
    const QR_TTL = 120000;
    const QR_UNVERIFIED = Symbol();
    let browserQr = null, qrProfileOwner = null, qrExpired = false, qrWriting = false;
    function browserQrProfileMatches(id) {
        return !qrWriting && browserQr?.state !== 'committing' && (qrProfileOwner === null || id === qrProfileOwner);
    }
    function resetBrowserQr(clearOwner = false) {
        if (browserQr) {
            clearTimeout(browserQr.timer);
            browserQr.token = browserQr.cookie = browserQr.user = browserQr.before = null;
        }
        browserQr = null;
        qrExpired = false;
        if (clearOwner) qrProfileOwner = null;
    }
    function expireBrowserQr(tx) {
        if (browserQr !== tx) return;
        resetBrowserQr();
        qrExpired = true;
    }
    function qrDeadline(tx, expires) {
        const now = Date.now();
        if (expires != null) {
            check(Number.isSafeInteger(expires) && expires >= 0);
            const end = expires <= 86400 ? now + expires * 1000 : expires <= 86400000 ? now + expires :
                expires < 10000000000 ? expires * 1000 : expires;
            tx.deadline = Math.min(tx.deadline, end);
        }
        clearTimeout(tx.timer);
        tx.timer = setTimeout(() => expireBrowserQr(tx), Math.max(0, tx.deadline - now));
    }
    function separateQrKeys(display, token) {
        if (typeof atob !== 'function' || typeof btoa !== 'function') return false;
        const forms = key => {
            const hex = Array.from(key, c => c.charCodeAt(0).toString(16).padStart(2, '0')).join('');
            const base64url = btoa(key).replaceAll('+', '-').replaceAll('/', '_').replace(/=+$/u, '');
            const values = [key, hex, base64url], compact = key.replace(/[-_]/gu, '');
            if (/^(?:[0-9a-f]{2})+$/iu.test(compact)) values.push(String.fromCharCode(...compact.match(/../gu).map(pair => parseInt(pair, 16))));
            try { values.push(atob(key.replaceAll('-', '+').replaceAll('_', '/'))); } catch { /* 不是 Base64 形态。 */ }
            return values.map(v => v.toLowerCase().replace(/[-_]/gu, ''));
        };
        const scan = forms(display), poll = forms(token);
        return !scan.some(a => poll.some(b => a.includes(b) || b.includes(a)));
    }
    function qrResponse(raw) {
        const data = JSON.parse(raw);
        check(data && typeof data === 'object' && !Array.isArray(data) && data.error == null);
        return data;
    }
    function issuedQrCookie(data) {
        const values = new Set();
        const add = value => {
            // RFC 6265 的 cookie-octet，可带一对外层引号；不接受属性、换行或多个不同票据。
            check(typeof value === 'string' && value.length > 0 && value.length <= 4096 &&
                /^(?:[\x21\x23-\x2b\x2d-\x3a\x3c-\x5b\x5d-\x7e]+|"[\x21\x23-\x2b\x2d-\x3a\x3c-\x5b\x5d-\x7e]+")$/u.test(value));
            values.add(value);
        };
        if (data.z_c0 != null) add(data.z_c0);
        for (const field of [data.cookie, data.cookies]) {
            if (field == null) continue;
            check(typeof field === 'string' && field.length <= 16384 && !controls.test(field));
            for (const part of field.split(';')) {
                const pair = part.trim();
                if (pair.startsWith('z_c0=')) add(pair.slice(5));
            }
        }
        check(values.size <= 1);
        return values.values().next().value ?? null;
    }

    function handleBrowserQr(op, {request, finish, live, entry, consent}) {
        const reply = data => finish('http', 200, JSON.stringify(data));
        let tx = browserQr;
        function expired() {
            if (op === 'loginQrPoll') reply({state: 'expired'}); else finish('expired');
        }
        function current() {
            if (tx && tx === browserQr && Date.now() >= tx.deadline) expireBrowserQr(tx);
            if (tx && tx === browserQr && live()) return true;
            if (!browserQr && qrExpired) expired(); else finish('denied');
            return false;
        }
        function bind() {
            tx.busy = true;
            entry.onQrFinish = kind => {
                if (tx !== browserQr) return;
                tx.busy = false;
                if (kind !== 'http') resetBrowserQr();
            };
        }
        // GM_cookie 的回调不经过共享请求的 onload；撤销、换码和超时后同样不可发布身份。
        const guarded = next => (...args) => {
            if (!current()) return;
            try { next(...args); } catch { finish('denied'); }
        };
        const readMe = next => request('GET', ME, guarded((status, raw) => {
            if (status === 401) {
                const failure = JSON.parse(raw)?.error;
                check(failure?.message === 'ERR_TICKET_NOT_EXIST' ||
                    (failure?.code === 100 && failure.message === 'ERR_LOGIN_TICKET_EXPIRED'));
                return next(null);
            }
            if (status !== 200) return finish('unavailable');
            next(profileBody(JSON.parse(raw))?.id ?? null);
        }), {anonymous: false});
        if (op === 'loginQrStart') {
            check(live() && !qrWriting);
            resetBrowserQr();
            if (!consent) return reply({state: 'cancelled'});
            check(live());
            tx = browserQr = {state: 'starting', deadline: Date.now() + QR_TTL, nextPoll: 0};
            bind();
            qrDeadline(tx, null);
            return readMe(before => {
                tx.before = before;
                request('POST', QR_NEW, guarded((status, raw) => {
                    if (status !== 200 && status !== 201) return finish('unavailable');
                    const data = qrResponse(raw), token = data.token ?? data.qrcode_token;
                    check(typeof token === 'string' && qrPart.test(token) && (data.qrcode_token == null || data.qrcode_token === token));
                    const display = typeof data.link === 'string' && data.link.length <= 512 && qrDisplay.exec(data.link);
                    if (!display || Object.keys(data).some(key => !['link', 'token', 'qrcode_token', 'expires_at'].includes(key)) ||
                        !separateQrKeys(display[1], token)) {
                        resetBrowserQr();
                        return reply({state: 'official'});
                    }
                    qrDeadline(tx, data.expires_at);
                    if (!current()) return;
                    tx.state = 'waiting';
                    tx.token = token;
                    reply({state: 'ready', link: data.link});
                }), {anonymous: true});
            });
        }
        if (!current()) return;
        if (op === 'loginQrPoll') {
            if (tx.state === 'confirmed') return reply({state: 'confirmed'});
            check(tx.state === 'waiting' || tx.state === 'scanned');
            if (tx.busy || Date.now() < tx.nextPoll) return reply({state: tx.state});
            bind();
            tx.nextPoll = Date.now() + 1000;
            return request('GET', `${QR_NEW}/${tx.token}/scan_info`, guarded((status, raw) => {
                if (status !== 200) return finish('unavailable');
                const data = qrResponse(raw), label = data.login_status?.toUpperCase();
                check(data.status == null || Number.isSafeInteger(data.status));
                if (data.status === 2 || ['EXPIRED', 'QR_CODE_EXPIRED', 'LOGIN_EXPIRED'].includes(label)) {
                    expireBrowserQr(tx);
                    return expired();
                }
                // status=1 只表示已扫描；即使响应附有 cookie 或身份字段也不能提交。
                if (data.status === 0 || data.status === 1) {
                    if (data.status === 1) tx.state = 'scanned';
                    return reply({state: tx.state});
                }
                check(data.success !== false && data.logged_in !== false &&
                    (label == null || ['CONFIRMED', 'LOGIN_SUCCESS', 'SUCCESS', 'OK', 'LOGGED_IN'].includes(label)) &&
                    (label != null || data.success === true || data.logged_in === true || data.user_id != null ||
                        (typeof data.access_token === 'string' && data.access_token.length > 0)));
                if (data.user_id != null) check(typeof data.user_id === 'string' && /^[\w-]{1,128}$/u.test(data.user_id) && !/^0+$/u.test(data.user_id));
                tx.cookie = issuedQrCookie(data);
                tx.user = data.user_id ?? null;
                check(tx.cookie !== null || tx.user !== null);
                tx.token = null;
                tx.state = 'confirmed';
                reply({state: 'confirmed'});
            }), {anonymous: true});
        }
        check(op === 'cookieSignIn' && !tx.busy && tx.state === 'confirmed');
        bind();
        if (!consent) {
            resetBrowserQr();
            return reply({authorized: false});
        }
        if (!current()) return;
        tx.state = 'committing';
        function publish(id) {
            check(id !== null && (tx.user === null || tx.user === id));
            resetBrowserQr();
            qrProfileOwner = id;
            rememberProfile(id);
            profileAllowed = true;
            notifyPermission();
            reply({authorized: true});
        }
        return readMe(before => {
            check(tx.before === null || tx.before === before);
            if (before !== null) {
                check(tx.user === before);
                return readMe(after => { check(after === before); publish(after); });
            }
            if (!tx.cookie) return finish('unavailable');
            if (cookieIssue) return finish('unsupported', 0, cookieIssue);
            const list = name => new Promise((resolve, reject) => GM_cookie.list({url: QR_SIGNIN, name}, (records, error) => {
                if (error != null || !Array.isArray(records)) reject(); else resolve(records);
            }));
            const done = invoke => new Promise((resolve, reject) => invoke(error => { if (error != null) reject(); else resolve(); }));
            const matches = (records, name, value, path) => {
                const c = records[0];
                return records.length === 1 && c?.name === name && c.value === value && c.path === path &&
                    c.domain === 'www.zhihu.com' && c.hostOnly === true && c.secure === true && c.httpOnly === true;
            };
            // Web Locks 仅协调同 origin 标签页；本地、Pages 与官网互不共享，临写前检查也不能原子阻止异源竞争。
            navigator.locks.request('zhihu++/qr-cookie/1', {ifAvailable: true}, async lock => {
                if (!current()) return;
                if (!lock) return finish('unavailable');
                if ((await list('z_c0')).length) return finish('denied');
                const probe = `zhpp_qr_probe_${crypto.randomUUID()}`;
                if (!current() || (await list(probe)).length) return finish('denied');
                if (!current()) return;
                const attrs = {url: QR_SIGNIN, secure: true, httpOnly: true};
                const expirationDate = Math.floor(Date.now() / 1000) + 60;
                let capable = false;
                try {
                    await done(cb => GM_cookie.set({...attrs, name: probe, value: '1', path: '/signin', expirationDate}, cb));
                    if (!current()) return;
                    const records = await list(probe);
                    capable = matches(records, probe, '1', '/signin') && records[0].expirationDate === expirationDate;
                } finally {
                    // 仅清理随机、无凭据的自有探针；GM_cookie.delete 无法按值原子删除真实票据。
                    await done(cb => GM_cookie.delete({url: QR_SIGNIN, name: probe}, cb));
                }
                if (!current()) return;
                if (!capable || (await list(probe)).length) return finish('unsupported', 0, 'cookie-attributes-unsupported');
                if (!current()) return;
                if ((await list('z_c0')).length) return finish('denied');
                if (!current()) return;
                // 原有的广义资料授权不能抢在写入后的身份校验之前发布候选账号。
                qrProfileOwner = QR_UNVERIFIED;
                qrWriting = true;
                try { await done(cb => GM_cookie.set({...attrs, name: 'z_c0', value: tx.cookie, path: '/'}, cb)); }
                finally { qrWriting = false; }
                if (!current()) return;
                if (!matches(await list('z_c0'), 'z_c0', tx.cookie, '/')) return finish('unavailable');
                if (!current()) return;
                readMe(after => {
                    check(after !== null && (tx.user === null || tx.user === after));
                    list('z_c0').then(guarded(records => {
                        if (!matches(records, 'z_c0', tx.cookie, '/')) return finish('unavailable');
                        publish(after);
                    })).catch(() => finish('unavailable'));
                });
            }).catch(() => finish('unavailable'));
        });
    }

    const consentPrompts = {
        authorizeProfile: () => chooseText(
            `Allow Zhihu++ at ${site} to verify your current Zhihu profile in this tab?`,
            `允许 ${site} 上的知乎++在此标签页核对当前知乎账号的基本资料？`,
        ),
        loginQrStart: () => chooseText(
            `Allow Zhihu++ at ${site} to request a Zhihu sign-in QR code and check whether this browser is already signed in?`,
            `允许 ${site} 上的 Zhihu++ 向知乎获取登录二维码，并检查浏览器是否已登录知乎？`,
        ),
        cookieSignIn: () => chooseText(
            `Allow Zhihu++ at ${site} to use the phone-confirmed account in this tab and read its basic profile? If signed out, this will sign the browser in to Zhihu. A different account stops sign-in. Do not sign in simultaneously from local Zhihu++, Pages or Zhihu itself; concurrent sign-ins could be replaced.`,
            `允许 ${site} 上的 Zhihu++ 在本标签页使用手机确认的账号，并读取其基本资料？若浏览器未登录，将同时登录知乎官网。检测到其他账号将停止；请勿同时在本地版、Pages 版或官网登录或切换账号，以免覆盖同时发生的登录。`,
        ),
    };
    for (const op of [...Object.keys(consentPrompts), 'verificationCheck']) {
        // 在真正的点击栈内检查激活；确认结果只存在脚本闭包，不信任页面声明的授权布尔值。
        window.addEventListener(`zhihu++/gesture/${op}/1`, event => {
            if (!trustedPage() || !event.cancelable || !userActivated()) return;
            const granted = readIssue === null && (op === 'verificationCheck' ||
                (op === 'authorizeProfile' && profileAllowed && browserQrProfileMatches(null)) ||
                window.confirm(consentPrompts[op]()));
            if (!trustedPage()) return;
            gestures.set(op, {granted, deadline: Date.now() + 5000});
            event.preventDefault();
        });
    }
    function authorizeFromMenu() {
        if (!trustedPage()) return;
        // 菜单本身是管理器的用户操作，复用相同的 /me 核验，而不是无声修改授权标志。
        handleBridgeRequest({type: TAG, op: 'authorizeProfile', id: '', query: ''}, {
            postMessage(result) {
                if (result.kind === 'accepted') return;
                const success = result.kind === 'http' && result.body === '{"authorized":true}';
                const detail = result.kind === 'unsupported' ? ` (${result.body})` : '';
                window.alert(success ? chooseText(
                    'Profile verified. Return to Zhihu++ to use this browser session.',
                    '账号资料核验成功。返回知乎++即可使用此浏览器会话。',
                ) : chooseText(
                    `Profile verification did not complete${detail}. Return to Zhihu++ and retry; open the official sign-in page if signed out.`,
                    `账号资料未完成核验${detail}。请返回知乎++重试；若未登录，请先打开知乎官方登录页。`,
                ));
            },
            close() {},
        }, true);
    }
    const menus = [
        ['Allow Zhihu++ to read my basic profile in this tab', '允许本标签页的 Zhihu++ 读取我的基本资料', authorizeFromMenu],
        ['Revoke profile access in this tab', '撤销本标签页的账号资料授权', revoke],
        ['Allow this tab to read the verified account’s history (refresh the account first)', '允许本标签页读取已验证账号的浏览历史（请先刷新账号）', () => {
            if (trustedPage() && profileAllowed && verifiedId !== null) historyOwner = verifiedId;
        }],
        ['Revoke history access in this tab', '撤销本标签页的浏览历史授权', () => revokeHistory('denied')],
    ];
    const menuIds = [];
    let menuLanguage;
    function updateMenuLabels() {
        const lang = document.documentElement?.lang || (navigator.languages || [navigator.language]).find(tag => /^(zh|en)(?:-|$)/i.test(tag));
        const chinese = /^zh(?:-|$)/i.test(lang);
        if (chinese === menuLanguage) return;
        menuLanguage = chinese;
        if (typeof GM_registerMenuCommand !== 'function') return;
        menus.forEach(([en, zh, action], i) => {
            menuIds[i] = GM_registerMenuCommand(`${chinese ? zh : en} — ${site}`, action, {id: menuIds[i]});
        });
    }
    function observeMenuLanguage() {
        updateMenuLabels();
        new MutationObserver(updateMenuLabels).observe(document.documentElement, {attributeFilter: ['lang']});
    }
    if (document.documentElement) observeMenuLanguage();
    else {
        updateMenuLabels();
        document.addEventListener('DOMContentLoaded', observeMenuLanguage, {once: true});
    }
    window.addEventListener('languagechange', updateMenuLabels);
    window.addEventListener('pagehide', () => {
        profileAllowed = false;
        gestures.clear();
        verifiedId = historyOwner = null;
        challenge = null;
        resetBrowserQr(true);
        for (const request of active) request.stop('cancelled');
    });

    window.addEventListener('message', event => {
        if (!trustedPage() || !event.isTrusted || event.source !== window || event.origin !== location.origin ||
            event.data?.type !== TAG || event.ports.length !== 1) return;
        handleBridgeRequest(event.data, event.ports[0]);
    });
    function handleBridgeRequest(data, port, menuConsent = false) {
        const {op, id, query: rawQuery} = data;
        const profile = op === 'profile';
        const history = op === 'history' || op === 'historySetting';
        const qr = op === 'loginQrStart' || op === 'loginQrPoll' || op === 'cookieSignIn';
        const login = op === 'authorizeProfile' || qr;
        const verification = op === 'verificationCheck';
        const owner = historyOwner;
        const pending = verification ? challenge : null;
        let handle, timer, settled = false;
        const entry = {profile: profile || login, history, stop(kind) { finish(kind); handle?.abort(); }};
        function finish(kind, status = 0, body = '') {
            if (settled) return;
            if (!trustedPage()) { kind = 'denied'; status = 0; body = ''; }
            settled = true;
            entry.onQrFinish?.(kind);
            if (entry.authorizing) {
                profileChecking = false;
                notifyPermission();
            }
            clearTimeout(timer);
            active.delete(entry);
            port.onmessage = null;
            if (pending?.checking === entry) pending.checking = null;
            port.postMessage(kind === 'challenge' ? {kind} : {kind, status, body});
            port.close();
        }
        const allowed = () => trustedPage() && (!profile || profileAllowed) && (!history || (owner !== null && historyOwner === owner && verifiedId === owner)) &&
            (!verification || (pending && pending === challenge && pending.owner === verifiedId));
        const live = () => !settled && allowed();
        function request(method, href, receive, options = {}) {
            check(!settled && allowed());
            const target = new URL(href);
            check((method === 'GET' || (qr && method === 'POST')) && [WWW, 'https://api.zhihu.com'].includes(target.origin) && !target.username && !target.password && !target.hash);
            if (login) { clearTimeout(timer); timer = setTimeout(() => entry.stop('unavailable'), 15000); }
            handle = GM_xmlhttpRequest({
                method,
                url: href,
                redirect: 'manual',
                anonymous: options.anonymous ?? (!profile && !history && !verification && op !== 'authorizeProfile'),
                nocache: true,
                ...(verification && href.startsWith(VERIFY) ? {headers: {Referer: pending.url}} : {}),
                onprogress: e => {
                    if (e.loaded > MAX_BODY || e.total > MAX_BODY) entry.stop('denied');
                },
                onabort: () => finish('cancelled'),
                onerror: () => finish('unavailable'),
                ontimeout: () => finish('unavailable'),
                onload: response => {
                    if (settled) return;
                    try {
                        const {status, finalUrl} = response;
                        check(allowed() && finalUrl === href && Number.isInteger(status) && status >= 200 && status <= 599);
                        if (status >= 300 && status < 400) {
                            const location = /^location:[\t ]*([^\r\n]+)$/imu.exec(response.responseHeaders ?? '')?.[1]?.trim();
                            const url = verificationUrl(location);
                            if (!url || verification) return finish('denied');
                            recordChallenge(url);
                            return finish('challenge');
                        }
                        const raw = response.responseText;
                        check(typeof raw === 'string' && raw.length <= MAX_BODY);
                        const url = !verification && (status === 403 || raw.includes('"error"')) && challengeFromBody(status, raw);
                        if (url) { recordChallenge(url); return finish('challenge'); }
                        if ((profile || history || op === 'authorizeProfile') && (status === 401 || status === 403)) {
                            let expired = false;
                            try {
                                const error = JSON.parse(raw).error;
                                expired = error?.code === 100 && error.message === 'ERR_LOGIN_TICKET_EXPIRED';
                            } catch { /* 非 JSON 错误不构成失效证据。 */ }
                            if (status === 401 || expired) {
                                if (history && target.origin !== WWW) return revokeHistory('expired');
                                rememberProfile(null);
                            }
                            if (!settled) finish(expired ? 'expired' : status === 401 ? 'guest' : 'denied');
                        } else {
                            receive(status, raw);
                        }
                    } catch { finish('denied'); }
                },
            });
        }
        const get = (href, receive) => request('GET', href, receive);
        // 登录 Cookie 可以只属于 www；读取历史前后还须核对 API 主机自己的身份。
        function withHistoryOwner(next) {
            get(ME, (status, raw) => {
                if (status !== 200) return finish('unavailable');
                if (profileId(JSON.parse(raw)) !== owner) return rememberProfile(null);
                get(HISTORY_SELF, (apiStatus, apiBody) => {
                    if (apiStatus !== 200) return finish('unavailable');
                    if (profileId(JSON.parse(apiBody)) !== owner) return revokeHistory('expired');
                    next();
                });
            });
        }
        port.postMessage({kind: 'accepted'});
        try {
            check(active.size < 12 && Object.keys(data).length === 4 &&
                ['type', 'op', 'id', 'query'].every(key => Object.hasOwn(data, key)) && typeof op === 'string');
            if (op === 'bridgeStatus') {
                check(trustedPage() && id === '' && rawQuery === '');
                return finish('http', 200, JSON.stringify(bridgeStatus()));
            }
            // 旧管理器可能忽略手动重定向；不以事后的 finalUrl 检查替代发请求前的能力门槛。
            if (readIssue) return finish('unsupported', 0, readIssue);
            check(allowed() && (!history || id === 'account-bound'));
            const query = parseQuery(rawQuery);
            active.add(entry);
            const cancel = e => { if (e.data === 'cancel') entry.stop('cancelled'); };
            port.onmessage = cancel;
            if (!login) timer = setTimeout(() => entry.stop('unavailable'), 15000);
            if (login || verification) {
                check(id === '' && rawQuery === '');
                let consent = menuConsent;
                if (op !== 'loginQrPoll' && !menuConsent) {
                    const gesture = gestures.get(op);
                    gestures.delete(op);
                    if (!gesture || Date.now() > gesture.deadline) return finish('unsupported', 0, 'gesture-required');
                    consent = gesture.granted;
                }
                if (op === 'authorizeProfile') {
                    if (!consent) return finish('http', 200, '{"authorized":false}');
                    check(!profileChecking && !qrWriting && browserQr?.state !== 'committing');
                    resetBrowserQr(true);
                    profileAllowed = false;
                    profileChecking = true;
                    entry.authorizing = true;
                    return get(ME, (status, raw) => {
                        if (status !== 200) return finish('unavailable');
                        const data = profileBody(JSON.parse(raw));
                        rememberProfile(data?.id ?? null);
                        if (data === null) return finish('guest');
                        profileAllowed = true;
                        finish('http', 200, '{"authorized":true}');
                    });
                }
                if (qr) return handleBrowserQr(op, {get, request, finish, live, entry, consent});
                check(consent && pending.opened && !pending.checking);
                pending.checking = entry;
                const appeal = new URL(VERIFY), session = new URL(pending.url).searchParams.get('session');
                if (session) appeal.searchParams.set('session', session);
                const withOwner = next => {
                    if (pending.owner === null) return next();
                    get(ME, (status, raw) => {
                        if (status !== 200 || profileId(JSON.parse(raw)) !== pending.owner) return finish('denied');
                        next();
                    });
                };
                return withOwner(() => get(appeal.href, (status, raw) => {
                    if (status !== 200) return finish('unavailable');
                    const json = JSON.parse(raw);
                    const verified = Boolean(json && typeof json === 'object' && !Array.isArray(json) && json.error == null && (json.code === 0 || json.block_level === 0));
                    if (!verified) return finish('http', 200, '{"verified":false}');
                    withOwner(() => {
                        if (!live()) return finish('denied');
                        challenge = null;
                        finish('http', 200, '{"verified":true}');
                    });
                }));
            }
            const url = new URL(destination(op, history ? '' : id, query));
            url.search = query.toString();
            const read = () => get(url.href, (status, raw) => {
                if (history) {
                    return withHistoryOwner(() => {
                        if (status !== 200) return finish('http', status);
                        if (op === 'historySetting') {
                            const json = JSON.parse(raw);
                            check(!json.error && typeof json.disabled === 'boolean');
                            finish('http', status, JSON.stringify({disabled: json.disabled}));
                        } else {
                            finish('http', status, historyBody(raw, query));
                        }
                    });
                }
                if (status !== 200) return finish('http', status);
                if (!profile) return finish('http', status, publicBody(raw, op, id, query));
                const data = profileBody(JSON.parse(raw));
                if (!browserQrProfileMatches(data?.id ?? null)) { rememberProfile(null); return finish('expired'); }
                rememberProfile(data?.id ?? null);
                if (data === null) finish('guest'); else finish('http', status, JSON.stringify(data));
            });
            if (history) {
                port.onmessage = e => {
                    if (settled) return;
                    port.onmessage = cancel;
                    if (e.data === 'cancel') return cancel(e);
                    if (!e.data || typeof e.data.owner !== 'string' || Object.keys(e.data).length !== 1) return finish('denied');
                    if (e.data.owner !== owner) return finish('expired');
                    try { withHistoryOwner(read); } catch { finish('denied'); }
                };
            } else read();
        } catch { finish('denied'); }
    }
})();
