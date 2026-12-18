// node_modules/cactus-needle/dist/browser/worker.js
var e = Object.create;
var t = Object.defineProperty;
var n = Object.getOwnPropertyDescriptor;
var r = Object.getOwnPropertyNames;
var i = Object.getPrototypeOf;
var a = Object.prototype.hasOwnProperty;
var o = (e3, t2) => () => (t2 || (e3((t2 = { exports: {} }).exports, t2), e3 = null), t2.exports);
var s = (e3, i2, o2, s2) => {
  if (i2 && typeof i2 == `object` || typeof i2 == `function`) for (var c2 = r(i2), l2 = 0, u2 = c2.length, d2; l2 < u2; l2++) d2 = c2[l2], !a.call(e3, d2) && d2 !== o2 && t(e3, d2, { get: ((e4) => i2[e4]).bind(null, d2), enumerable: !(s2 = n(i2, d2)) || s2.enumerable });
  return e3;
};
var c = /* @__PURE__ */ ((n2, r2, o2) => (o2 = n2 == null ? {} : e(i(n2)), s(r2 || !n2 || !n2.__esModule || !a.call(n2, `default`) ? t(o2, `default`, { value: n2, enumerable: true }) : o2, n2)))((/* @__PURE__ */ o(((e3, t2) => {
  var n2 = (() => {
    var e4 = globalThis.document?.currentScript?.src;
    return async function(t3 = {}) {
      var n3 = t3, r2 = !!globalThis.window, i2 = !!globalThis.WorkerGlobalScope, a2 = `./this.program`;
      i2 && (e4 = self.location.href);
      var o2 = ``;
      function s2(e5) {
        return o2 + e5;
      }
      var c2, l2;
      if (r2 || i2) {
        try {
          o2 = new URL(`.`, e4).href;
        } catch {
        }
        i2 && (l2 = (e5) => {
          var t4 = new XMLHttpRequest();
          return t4.open(`GET`, e5, false), t4.responseType = `arraybuffer`, t4.send(null), new Uint8Array(t4.response);
        }), c2 = async (e5) => {
          var t4 = await fetch(e5, { credentials: `same-origin` });
          if (t4.ok) return t4.arrayBuffer();
          throw Error(t4.status + ` : ` + t4.url);
        };
      }
      var u2 = console.log.bind(console), d2 = console.error.bind(console), f2, p2 = false;
      function m2() {
        return Q.buffer;
      }
      function h2() {
        if (!C2?.buffer?.resizable) {
          var e5 = m2();
          C2 = new Int8Array(e5), J = new Int16Array(e5), n3.HEAPU8 = V = new Uint8Array(e5), k2 = new Int32Array(e5), E2 = new Uint32Array(e5), K = new BigInt64Array(e5);
        }
      }
      function ee2() {
        !n3.noFSInit && !W.initialized && W.init(), B.init(), $.r(), W.ignorePermissions = false;
      }
      function g2(e5) {
        throw e5 = `Aborted(${e5})`, d2(e5), p2 = true, e5 += `. Build with -sASSERTIONS for more info.`, new WebAssembly.RuntimeError(e5);
      }
      var _2;
      function v2() {
        return s2(`needle.wasm`);
      }
      function y2(e5) {
        if (e5 == _2 && f2) return new Uint8Array(f2);
        if (l2) return l2(e5);
        throw `both async and sync fetching of the wasm failed`;
      }
      async function b2(e5) {
        if (!f2) try {
          var t4 = await c2(e5);
          return new Uint8Array(t4);
        } catch {
        }
        return y2(e5);
      }
      async function x2(e5, t4) {
        try {
          var n4 = await b2(e5);
          return await WebAssembly.instantiate(n4, t4);
        } catch (e6) {
          d2(`failed to asynchronously prepare wasm: ${e6}`), g2(e6);
        }
      }
      async function te2(e5, t4, n4) {
        if (!e5) try {
          var r3 = fetch(t4, { credentials: `same-origin` });
          return await WebAssembly.instantiateStreaming(r3, n4);
        } catch (e6) {
          d2(`wasm streaming compile failed: ${e6}`), d2(`falling back to ArrayBuffer instantiation`);
        }
        return x2(t4, n4);
      }
      function ne2() {
        return { a: lt };
      }
      async function S2() {
        function e5(e6) {
          return $ = e6.exports, ct($), h2(), $;
        }
        function t4(t5) {
          return e5(t5.instance);
        }
        var n4 = ne2();
        return _2 ??= v2(), t4(await te2(f2, _2, n4));
      }
      var C2, w2 = (e5) => at(e5), T2 = () => st(), E2;
      class D2 {
        constructor(e5) {
          this.excPtr = e5, this.ptr = e5 - 24;
        }
        set_type(e5) {
          E2[this.ptr + 4 >> 2] = e5;
        }
        get_type() {
          return E2[this.ptr + 4 >> 2];
        }
        set_destructor(e5) {
          E2[this.ptr + 8 >> 2] = e5;
        }
        get_destructor() {
          return E2[this.ptr + 8 >> 2];
        }
        set_caught(e5) {
          e5 = +!!e5, C2[this.ptr + 12] = e5;
        }
        get_caught() {
          return C2[this.ptr + 12] != 0;
        }
        set_rethrown(e5) {
          e5 = +!!e5, C2[this.ptr + 13] = e5;
        }
        get_rethrown() {
          return C2[this.ptr + 13] != 0;
        }
        init(e5, t4) {
          this.set_adjusted_ptr(0), this.set_type(e5), this.set_destructor(t4);
        }
        set_adjusted_ptr(e5) {
          E2[this.ptr + 16 >> 2] = e5;
        }
        get_adjusted_ptr() {
          return E2[this.ptr + 16 >> 2];
        }
      }
      var re2 = 0, O2 = (e5, t4, n4) => {
        new D2(e5).init(t4, n4), re2++, g2();
      }, k2, A2 = () => {
        var e5 = k2[q.varargs >> 2];
        return q.varargs += 4, e5;
      }, j2 = A2, M2 = { isAbs: (e5) => e5.charAt(0) === `/`, splitPath: (e5) => /^(\/?|)([\s\S]*?)((?:\.{1,2}|[^\/]+?|)(\.[^.\/]*|))(?:[\/]*)$/.exec(e5).slice(1), normalizeArray: (e5, t4) => {
        for (var n4 = 0, r3 = e5.length - 1; r3 >= 0; r3--) {
          var i3 = e5[r3];
          i3 === `.` ? e5.splice(r3, 1) : i3 === `..` ? (e5.splice(r3, 1), n4++) : n4 && (e5.splice(r3, 1), n4--);
        }
        if (t4) for (; n4; n4--) e5.unshift(`..`);
        return e5;
      }, normalize: (e5) => {
        var t4 = M2.isAbs(e5), n4 = e5.slice(-1) === `/`;
        return e5 = M2.normalizeArray(e5.split(`/`).filter((e6) => !!e6), !t4).join(`/`), !e5 && !t4 && (e5 = `.`), e5 && n4 && (e5 += `/`), (t4 ? `/` : ``) + e5;
      }, dirname: (e5) => {
        var t4 = M2.splitPath(e5), n4 = t4[0], r3 = t4[1];
        return !n4 && !r3 ? `.` : (r3 &&= r3.slice(0, -1), n4 + r3);
      }, basename: (e5) => e5 && e5.match(/([^\/]+|\/)\/*$/)[1], join: (...e5) => M2.normalize(e5.join(`/`)), join2: (e5, t4) => M2.normalize(e5 + `/` + t4) }, N2 = () => (e5) => (crypto.getRandomValues(e5), 0), P2 = (e5) => (P2 = N2())(e5), F2 = { resolve: (...e5) => {
        for (var t4 = ``, n4 = false, r3 = e5.length - 1; r3 >= -1 && !n4; r3--) {
          var i3 = r3 >= 0 ? e5[r3] : W.cwd();
          if (typeof i3 != `string`) throw TypeError(`Arguments to path.resolve must be strings`);
          if (!i3) return ``;
          t4 = i3 + `/` + t4, n4 = M2.isAbs(i3);
        }
        return t4 = M2.normalizeArray(t4.split(`/`).filter((e6) => !!e6), !n4).join(`/`), (n4 ? `/` : ``) + t4 || `.`;
      }, relative: (e5, t4) => {
        e5 = F2.resolve(e5).slice(1), t4 = F2.resolve(t4).slice(1);
        function n4(e6) {
          for (var t5 = 0; t5 < e6.length && e6[t5] === ``; t5++) ;
          for (var n5 = e6.length - 1; n5 >= 0 && e6[n5] === ``; n5--) ;
          return t5 > n5 ? [] : e6.slice(t5, n5 - t5 + 1);
        }
        for (var r3 = n4(e5.split(`/`)), i3 = n4(t4.split(`/`)), a3 = Math.min(r3.length, i3.length), o3 = a3, s3 = 0; s3 < a3; s3++) if (r3[s3] !== i3[s3]) {
          o3 = s3;
          break;
        }
        for (var c3 = [], s3 = o3; s3 < r3.length; s3++) c3.push(`..`);
        return c3 = c3.concat(i3.slice(o3)), c3.join(`/`);
      } }, ie = globalThis.TextDecoder && new TextDecoder(), ae = (e5, t4, n4, r3) => {
        var i3 = t4 + n4;
        if (r3) return i3;
        for (; e5[t4] && !(t4 >= i3); ) ++t4;
        return t4;
      }, I = (e5, t4 = 0, n4, r3) => {
        var i3 = ae(e5, t4, n4, r3);
        if (i3 - t4 > 16 && e5.buffer && ie) return ie.decode(e5.subarray(t4, i3));
        for (var a3 = ``; t4 < i3; ) {
          var o3 = e5[t4++];
          if (!(o3 & 128)) a3 += String.fromCharCode(o3);
          else {
            var s3 = e5[t4++] & 63;
            if ((o3 & 224) == 192) a3 += String.fromCharCode((o3 & 31) << 6 | s3);
            else {
              var c3 = e5[t4++] & 63;
              if (o3 = (o3 & 240) == 224 ? (o3 & 15) << 12 | s3 << 6 | c3 : (o3 & 7) << 18 | s3 << 12 | c3 << 6 | e5[t4++] & 63, o3 < 65536) a3 += String.fromCharCode(o3);
              else {
                var l3 = o3 - 65536;
                a3 += String.fromCharCode(55296 | l3 >> 10, 56320 | l3 & 1023);
              }
            }
          }
        }
        return a3;
      }, L = [], R = (e5) => {
        for (var t4 = 0, n4 = 0; n4 < e5.length; ++n4) {
          var r3 = e5.charCodeAt(n4);
          r3 <= 127 ? t4++ : r3 <= 2047 ? t4 += 2 : r3 >= 55296 && r3 <= 57343 ? (t4 += 4, ++n4) : t4 += 3;
        }
        return t4;
      }, oe = (e5, t4, n4, r3) => {
        if (!(r3 > 0)) return 0;
        for (var i3 = n4, a3 = n4 + r3 - 1, o3 = 0; o3 < e5.length; ++o3) {
          var s3 = e5.codePointAt(o3);
          if (s3 <= 127) {
            if (n4 >= a3) break;
            t4[n4++] = s3;
          } else if (s3 <= 2047) {
            if (n4 + 1 >= a3) break;
            t4[n4++] = 192 | s3 >> 6, t4[n4++] = 128 | s3 & 63;
          } else if (s3 <= 65535) {
            if (n4 + 2 >= a3) break;
            t4[n4++] = 224 | s3 >> 12, t4[n4++] = 128 | s3 >> 6 & 63, t4[n4++] = 128 | s3 & 63;
          } else {
            if (n4 + 3 >= a3) break;
            t4[n4++] = 240 | s3 >> 18, t4[n4++] = 128 | s3 >> 12 & 63, t4[n4++] = 128 | s3 >> 6 & 63, t4[n4++] = 128 | s3 & 63, o3++;
          }
        }
        return t4[n4] = 0, n4 - i3;
      }, z = (e5, t4, n4) => {
        var r3 = n4 > 0 ? n4 : R(e5) + 1, i3 = Array(r3), a3 = oe(e5, i3, 0, i3.length);
        return t4 && (i3.length = a3), i3;
      }, se = () => {
        if (!L.length) {
          var e5 = null;
          if (globalThis.window?.prompt && (e5 = window.prompt(`Input: `), e5 !== null && (e5 += `
`)), !e5) return null;
          L = z(e5, true);
        }
        return L.shift();
      }, B = { ttys: [], init() {
      }, shutdown() {
      }, register(e5, t4) {
        B.ttys[e5] = { input: [], output: [], ops: t4 }, W.registerDevice(e5, B.stream_ops);
      }, stream_ops: { open(e5) {
        var t4 = B.ttys[e5.node.rdev];
        if (!t4) throw new W.ErrnoError(43);
        e5.tty = t4, e5.seekable = false;
      }, close(e5) {
        e5.tty.ops.fsync(e5.tty);
      }, fsync(e5) {
        e5.tty.ops.fsync(e5.tty);
      }, read(e5, t4, n4, r3, i3) {
        if (!e5.tty || !e5.tty.ops.get_char) throw new W.ErrnoError(60);
        for (var a3 = 0, o3 = 0; o3 < r3; o3++) {
          var s3;
          try {
            s3 = e5.tty.ops.get_char(e5.tty);
          } catch {
            throw new W.ErrnoError(29);
          }
          if (s3 === void 0 && a3 === 0) throw new W.ErrnoError(6);
          if (s3 == null) break;
          a3++, t4[n4 + o3] = s3;
        }
        return a3 && (e5.node.atime = Date.now()), a3;
      }, write(e5, t4, n4, r3, i3) {
        if (!e5.tty || !e5.tty.ops.put_char) throw new W.ErrnoError(60);
        try {
          for (var a3 = 0; a3 < r3; a3++) e5.tty.ops.put_char(e5.tty, t4[n4 + a3]);
        } catch {
          throw new W.ErrnoError(29);
        }
        return r3 && (e5.node.mtime = e5.node.ctime = Date.now()), a3;
      } }, default_tty_ops: { get_char(e5) {
        return se();
      }, put_char(e5, t4) {
        t4 === null || t4 === 10 ? (u2(I(e5.output)), e5.output = []) : t4 != 0 && e5.output.push(t4);
      }, fsync(e5) {
        e5.output?.length > 0 && (u2(I(e5.output)), e5.output = []);
      }, ioctl_tcgets(e5) {
        return { c_iflag: 25856, c_oflag: 5, c_cflag: 191, c_lflag: 35387, c_cc: [3, 28, 127, 21, 4, 0, 1, 0, 17, 19, 26, 0, 18, 15, 23, 22, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0] };
      }, ioctl_tcsets(e5, t4, n4) {
        return 0;
      }, ioctl_tiocgwinsz(e5) {
        return [24, 80];
      } }, default_tty1_ops: { put_char(e5, t4) {
        t4 === null || t4 === 10 ? (d2(I(e5.output)), e5.output = []) : t4 != 0 && e5.output.push(t4);
      }, fsync(e5) {
        e5.output?.length > 0 && (d2(I(e5.output)), e5.output = []);
      } } }, V, ce = (e5, t4) => V.fill(0, e5, e5 + t4), le = (e5, t4) => Math.ceil(e5 / t4) * t4, ue = (e5) => {
        e5 = le(e5, 65536);
        var t4 = it(65536, e5);
        return t4 && ce(t4, e5), t4;
      }, H = { ops_table: null, mount(e5) {
        return H.createNode(null, `/`, 16895, 0);
      }, createNode(e5, t4, n4, r3) {
        if (W.isBlkdev(n4) || W.isFIFO(n4)) throw new W.ErrnoError(63);
        H.ops_table ||= { dir: { node: { getattr: H.node_ops.getattr, setattr: H.node_ops.setattr, lookup: H.node_ops.lookup, mknod: H.node_ops.mknod, rename: H.node_ops.rename, unlink: H.node_ops.unlink, rmdir: H.node_ops.rmdir, readdir: H.node_ops.readdir, symlink: H.node_ops.symlink }, stream: { llseek: H.stream_ops.llseek } }, file: { node: { getattr: H.node_ops.getattr, setattr: H.node_ops.setattr }, stream: { llseek: H.stream_ops.llseek, read: H.stream_ops.read, write: H.stream_ops.write, mmap: H.stream_ops.mmap, msync: H.stream_ops.msync } }, link: { node: { getattr: H.node_ops.getattr, setattr: H.node_ops.setattr, readlink: H.node_ops.readlink }, stream: {} }, chrdev: { node: { getattr: H.node_ops.getattr, setattr: H.node_ops.setattr }, stream: W.chrdev_stream_ops } };
        var i3 = W.createNode(e5, t4, n4, r3);
        return W.isDir(i3.mode) ? (i3.node_ops = H.ops_table.dir.node, i3.stream_ops = H.ops_table.dir.stream, i3.contents = {}) : W.isFile(i3.mode) ? (i3.node_ops = H.ops_table.file.node, i3.stream_ops = H.ops_table.file.stream, i3.usedBytes = 0, i3.contents = H.emptyFileContents ??= /* @__PURE__ */ new Uint8Array()) : W.isLink(i3.mode) ? (i3.node_ops = H.ops_table.link.node, i3.stream_ops = H.ops_table.link.stream) : W.isChrdev(i3.mode) && (i3.node_ops = H.ops_table.chrdev.node, i3.stream_ops = H.ops_table.chrdev.stream), i3.atime = i3.mtime = i3.ctime = Date.now(), e5 && (e5.contents[t4] = i3, e5.atime = e5.mtime = e5.ctime = i3.atime), i3;
      }, getFileDataAsTypedArray(e5) {
        return e5.contents.subarray(0, e5.usedBytes);
      }, expandFileStorage(e5, t4) {
        var n4 = e5.contents.length;
        if (!(n4 >= t4)) {
          t4 = Math.max(t4, n4 * (n4 < 1048576 ? 2 : 1.125) >>> 0), n4 && (t4 = Math.max(t4, 256));
          var r3 = H.getFileDataAsTypedArray(e5);
          e5.contents = new Uint8Array(t4), e5.contents.set(r3);
        }
      }, resizeFileStorage(e5, t4) {
        if (e5.usedBytes != t4) {
          var n4 = e5.contents;
          e5.contents = new Uint8Array(t4), e5.contents.set(n4.subarray(0, Math.min(t4, e5.usedBytes))), e5.usedBytes = t4;
        }
      }, node_ops: { getattr(e5) {
        var t4 = {};
        return t4.dev = W.isChrdev(e5.mode) ? e5.id : 1, t4.ino = e5.id, t4.mode = e5.mode, t4.nlink = 1, t4.uid = 0, t4.gid = 0, t4.rdev = e5.rdev, t4.size = W.isDir(e5.mode) ? 4096 : W.isFile(e5.mode) ? e5.usedBytes : W.isLink(e5.mode) ? e5.link.length : 0, t4.atime = new Date(e5.atime), t4.mtime = new Date(e5.mtime), t4.ctime = new Date(e5.ctime), t4.blksize = 4096, t4.blocks = Math.ceil(t4.size / t4.blksize), t4;
      }, setattr(e5, t4) {
        for (let n4 of [`mode`, `atime`, `mtime`, `ctime`]) t4[n4] != null && (e5[n4] = t4[n4]);
        t4.size !== void 0 && H.resizeFileStorage(e5, t4.size);
      }, lookup(e5, t4) {
        throw H.doesNotExistError || (H.doesNotExistError = new W.ErrnoError(44), H.doesNotExistError.stack = `<generic error, no stack>`), H.doesNotExistError;
      }, mknod(e5, t4, n4, r3) {
        return H.createNode(e5, t4, n4, r3);
      }, rename(e5, t4, n4) {
        var r3;
        try {
          r3 = W.lookupNode(t4, n4);
        } catch {
        }
        if (r3) {
          if (W.isDir(e5.mode)) for (var i3 in r3.contents) throw new W.ErrnoError(55);
          W.hashRemoveNode(r3);
        }
        delete e5.parent.contents[e5.name], t4.contents[n4] = e5, e5.name = n4, t4.ctime = t4.mtime = e5.parent.ctime = e5.parent.mtime = Date.now();
      }, unlink(e5, t4) {
        delete e5.contents[t4], e5.ctime = e5.mtime = Date.now();
      }, rmdir(e5, t4) {
        for (var n4 in W.lookupNode(e5, t4).contents) throw new W.ErrnoError(55);
        delete e5.contents[t4], e5.ctime = e5.mtime = Date.now();
      }, readdir(e5) {
        return [`.`, `..`, ...Object.keys(e5.contents)];
      }, symlink(e5, t4, n4) {
        var r3 = H.createNode(e5, t4, 41471, 0);
        return r3.link = n4, r3;
      }, readlink(e5) {
        if (!W.isLink(e5.mode)) throw new W.ErrnoError(28);
        return e5.link;
      } }, stream_ops: { read(e5, t4, n4, r3, i3) {
        var a3 = e5.node.contents;
        if (i3 >= e5.node.usedBytes) return 0;
        var o3 = Math.min(e5.node.usedBytes - i3, r3);
        return t4.set(a3.subarray(i3, i3 + o3), n4), o3;
      }, write(e5, t4, n4, r3, i3, a3) {
        if (t4.buffer === C2.buffer && (a3 = false), !r3) return 0;
        var o3 = e5.node;
        return o3.mtime = o3.ctime = Date.now(), a3 ? (o3.contents = t4.subarray(n4, n4 + r3), o3.usedBytes = r3) : o3.usedBytes === 0 && i3 === 0 ? (o3.contents = t4.slice(n4, n4 + r3), o3.usedBytes = r3) : (H.expandFileStorage(o3, i3 + r3), o3.contents.set(t4.subarray(n4, n4 + r3), i3), o3.usedBytes = Math.max(o3.usedBytes, i3 + r3)), r3;
      }, llseek(e5, t4, n4) {
        var r3 = t4;
        if (n4 === 1 ? r3 += e5.position : n4 === 2 && W.isFile(e5.node.mode) && (r3 += e5.node.usedBytes), r3 < 0) throw new W.ErrnoError(28);
        return r3;
      }, mmap(e5, t4, n4, r3, i3) {
        if (!W.isFile(e5.node.mode)) throw new W.ErrnoError(43);
        var a3, o3, s3 = e5.node.contents;
        if (!(i3 & 2) && s3.buffer === C2.buffer) o3 = false, a3 = s3.byteOffset;
        else {
          if (o3 = true, a3 = ue(t4), !a3) throw new W.ErrnoError(48);
          s3 && ((n4 > 0 || n4 + t4 < s3.length) && (s3 = s3.subarray ? s3.subarray(n4, n4 + t4) : Array.prototype.slice.call(s3, n4, n4 + t4)), C2.set(s3, a3));
        }
        return { ptr: a3, allocated: o3 };
      }, msync(e5, t4, n4, r3, i3) {
        return H.stream_ops.write(e5, t4, 0, r3, n4, false), 0;
      } } }, de = (e5) => {
        if (typeof e5 != `string`) return e5;
        var t4 = { r: 0, "r+": 2, w: 577, "w+": 578, a: 1089, "a+": 1090 }[e5];
        if (t4 === void 0) throw Error(`Unknown file open mode: ${e5}`);
        return t4;
      }, fe = (e5) => (typeof e5 == `string` && (e5 = z(e5, true)), e5.subarray || (e5 = new Uint8Array(e5)), e5), pe = (e5, t4) => {
        var n4 = 0;
        return e5 && (n4 |= 365), t4 && (n4 |= 146), n4;
      }, me = async (e5) => {
        var t4 = await c2(e5);
        return new Uint8Array(t4);
      }, he = (...e5) => W.createDataFile(...e5), ge = (e5) => e5, _e = null, ve = async () => _e, U = 0, ye = null, be = (e5) => {
        U--, U || ye();
      }, xe = (e5) => {
        U || (_e = new Promise((e6) => ye = e6)), U++;
      }, Se = [], Ce = async (e5, t4) => {
        typeof Browser < `u` && Browser.init();
        for (var n4 of Se) if (n4.canHandle(t4)) return n4.handle(e5, t4);
        return e5;
      }, we = async (e5, t4, n4, r3, i3, a3, o3, s3) => {
        var c3 = t4 ? F2.resolve(M2.join2(e5, t4)) : e5, l3 = ge(`cp ${c3}`);
        xe(l3);
        try {
          var u3 = n4;
          typeof n4 == `string` && (u3 = await me(n4)), u3 = await Ce(u3, c3), s3?.(), a3 || he(e5, t4, u3, r3, i3, o3);
        } finally {
          be(l3);
        }
      }, Te = (e5, t4, n4, r3, i3, a3, o3, s3, c3, l3) => {
        we(e5, t4, n4, r3, i3, s3, c3, l3).then(a3).catch(o3);
      }, W = { root: null, mounts: [], devices: {}, streams: [], nextInode: 1, nameTable: null, currentPath: `/`, initialized: false, ignorePermissions: true, filesystems: null, syncFSRequests: 0, ErrnoError: class {
        name = `ErrnoError`;
        constructor(e5) {
          this.errno = e5;
        }
      }, FSStream: class {
        shared = {};
        get object() {
          return this.node;
        }
        set object(e5) {
          this.node = e5;
        }
        get isRead() {
          return (this.flags & 2097155) != 1;
        }
        get isWrite() {
          return !!(this.flags & 2097155);
        }
        get isAppend() {
          return this.flags & 1024;
        }
        get flags() {
          return this.shared.flags;
        }
        set flags(e5) {
          this.shared.flags = e5;
        }
        get position() {
          return this.shared.position;
        }
        set position(e5) {
          this.shared.position = e5;
        }
      }, FSNode: class {
        node_ops = {};
        stream_ops = {};
        readMode = 365;
        writeMode = 146;
        mounted = null;
        constructor(e5, t4, n4, r3) {
          e5 ||= this, this.parent = e5, this.mount = e5.mount, this.id = W.nextInode++, this.name = t4, this.mode = n4, this.rdev = r3, this.atime = this.mtime = this.ctime = Date.now();
        }
        get read() {
          return (this.mode & this.readMode) === this.readMode;
        }
        set read(e5) {
          e5 ? this.mode |= this.readMode : this.mode &= ~this.readMode;
        }
        get write() {
          return (this.mode & this.writeMode) === this.writeMode;
        }
        set write(e5) {
          e5 ? this.mode |= this.writeMode : this.mode &= ~this.writeMode;
        }
        get isFolder() {
          return W.isDir(this.mode);
        }
        get isDevice() {
          return W.isChrdev(this.mode);
        }
        addListener(e5, t4 = false) {
          var n4 = { cb: e5, exclusive: t4 }, r3 = this.listeners ??= /* @__PURE__ */ new Set();
          return r3.add(n4), { listeners: r3, entry: n4 };
        }
        notifyListeners(e5) {
          if (this.listeners) {
            var t4;
            for (var n4 of this.listeners) n4.exclusive ? (t4 ||= []).push(n4) : n4.cb(e5);
            if (t4) {
              var r3 = (this.exclTurn || 0) % t4.length;
              this.exclTurn = r3 + 1, t4[r3].cb(e5);
            }
          }
        }
      }, lookupPath(e5, t4 = {}) {
        if (!e5) throw new W.ErrnoError(44);
        t4.follow_mount ??= true, M2.isAbs(e5) || (e5 = W.cwd() + `/` + e5);
        linkloop: for (var n4 = 0; n4 < 40; n4++) {
          for (var r3 = e5.split(`/`).filter((e6) => !!e6), i3 = W.root, a3 = `/`, o3 = 0; o3 < r3.length; o3++) {
            var s3 = o3 === r3.length - 1;
            if (s3 && t4.parent) break;
            if (r3[o3] !== `.`) {
              if (r3[o3] === `..`) {
                if (a3 = M2.dirname(a3), W.isRoot(i3)) {
                  e5 = a3 + `/` + r3.slice(o3 + 1).join(`/`), n4--;
                  continue linkloop;
                }
                i3 = i3.parent;
              } else {
                a3 = M2.join2(a3, r3[o3]);
                try {
                  i3 = W.lookupNode(i3, r3[o3]);
                } catch (e6) {
                  if (e6?.errno === 44 && s3 && t4.noent_okay) return { path: a3 };
                  throw e6;
                }
                if (W.isMountpoint(i3) && (!s3 || t4.follow_mount) && (i3 = i3.mounted.root), W.isLink(i3.mode) && (!s3 || t4.follow)) {
                  if (!i3.node_ops.readlink) throw new W.ErrnoError(52);
                  var c3 = i3.node_ops.readlink(i3);
                  M2.isAbs(c3) || (c3 = M2.dirname(a3) + `/` + c3), e5 = c3 + `/` + r3.slice(o3 + 1).join(`/`);
                  continue linkloop;
                }
              }
            }
          }
          return { path: a3, node: i3 };
        }
        throw new W.ErrnoError(32);
      }, getPath(e5) {
        for (var t4; ; ) {
          if (W.isRoot(e5)) {
            var n4 = e5.mount.mountpoint;
            return t4 ? n4[n4.length - 1] === `/` ? n4 + t4 : `${n4}/${t4}` : n4;
          }
          t4 = t4 ? `${e5.name}/${t4}` : e5.name, e5 = e5.parent;
        }
      }, hashName(e5, t4) {
        for (var n4 = 0, r3 = 0; r3 < t4.length; r3++) n4 = (n4 << 5) - n4 + t4.charCodeAt(r3) | 0;
        return (e5 + n4 >>> 0) % W.nameTable.length;
      }, hashAddNode(e5) {
        var t4 = W.hashName(e5.parent.id, e5.name);
        e5.name_next = W.nameTable[t4], W.nameTable[t4] = e5;
      }, hashRemoveNode(e5) {
        var t4 = W.hashName(e5.parent.id, e5.name);
        if (W.nameTable[t4] === e5) W.nameTable[t4] = e5.name_next;
        else for (var n4 = W.nameTable[t4]; n4; ) {
          if (n4.name_next === e5) {
            n4.name_next = e5.name_next;
            break;
          }
          n4 = n4.name_next;
        }
      }, lookupNode(e5, t4) {
        var n4 = W.mayLookup(e5);
        if (n4) throw new W.ErrnoError(n4);
        for (var r3 = W.hashName(e5.id, t4), i3 = W.nameTable[r3]; i3; i3 = i3.name_next) {
          var a3 = i3.name;
          if (i3.parent.id === e5.id && a3 === t4) return i3;
        }
        return W.lookup(e5, t4);
      }, createNode(e5, t4, n4, r3) {
        var i3 = new W.FSNode(e5, t4, n4, r3);
        return W.hashAddNode(i3), i3;
      }, destroyNode(e5) {
        W.hashRemoveNode(e5);
      }, isRoot(e5) {
        return e5 === e5.parent;
      }, isMountpoint(e5) {
        return !!e5.mounted;
      }, isFile(e5) {
        return (e5 & 61440) == 32768;
      }, isDir(e5) {
        return (e5 & 61440) == 16384;
      }, isLink(e5) {
        return (e5 & 61440) == 40960;
      }, isChrdev(e5) {
        return (e5 & 61440) == 8192;
      }, isBlkdev(e5) {
        return (e5 & 61440) == 24576;
      }, isFIFO(e5) {
        return (e5 & 61440) == 4096;
      }, isSocket(e5) {
        return (e5 & 49152) == 49152;
      }, flagsToPermissionString(e5) {
        var t4 = [`r`, `w`, `rw`][e5 & 3];
        return e5 & 512 && (t4 += `w`), t4;
      }, nodePermissions(e5, t4) {
        return W.ignorePermissions ? 0 : t4.includes(`r`) && !(e5.mode & 292) || t4.includes(`w`) && !(e5.mode & 146) || t4.includes(`x`) && !(e5.mode & 73) ? 2 : 0;
      }, mayLookup(e5) {
        return W.isDir(e5.mode) ? W.nodePermissions(e5, `x`) || (e5.node_ops.lookup ? 0 : 2) : 54;
      }, mayCreate(e5, t4) {
        if (!W.isDir(e5.mode)) return 54;
        try {
          return W.lookupNode(e5, t4), 20;
        } catch {
        }
        return W.nodePermissions(e5, `wx`);
      }, mayDelete(e5, t4, n4) {
        var r3;
        try {
          r3 = W.lookupNode(e5, t4);
        } catch (e6) {
          return e6.errno;
        }
        var i3 = W.nodePermissions(e5, `wx`);
        if (i3) return i3;
        if (n4) {
          if (!W.isDir(r3.mode)) return 54;
          if (W.isRoot(r3) || W.getPath(r3) === W.cwd()) return 10;
        } else if (W.isDir(r3.mode)) return 31;
        return 0;
      }, mayOpen(e5, t4) {
        if (!e5) return 44;
        if (W.isLink(e5.mode)) return 32;
        var n4 = W.flagsToPermissionString(t4);
        return W.isDir(e5.mode) && (n4 !== `r` || t4 & 576) ? 31 : W.nodePermissions(e5, n4);
      }, checkOpExists(e5, t4) {
        if (!e5) throw new W.ErrnoError(t4);
        return e5;
      }, MAX_OPEN_FDS: 4096, nextfd() {
        for (var e5 = 0; e5 <= W.MAX_OPEN_FDS; e5++) if (!W.streams[e5]) return e5;
        throw new W.ErrnoError(33);
      }, getStreamChecked(e5) {
        var t4 = W.getStream(e5);
        if (!t4) throw new W.ErrnoError(8);
        return t4;
      }, getStream: (e5) => W.streams[e5], createStream(e5, t4 = -1) {
        return e5 = Object.assign(new W.FSStream(), e5), t4 == -1 && (t4 = W.nextfd()), e5.fd = t4, W.streams[t4] = e5, e5;
      }, closeStream(e5) {
        W.streams[e5] = null;
      }, dupStream(e5, t4 = -1) {
        var n4 = W.createStream(e5, t4);
        return n4.stream_ops?.dup?.(n4), n4;
      }, doSetAttr(e5, t4, n4) {
        var r3 = e5?.stream_ops.setattr, i3 = r3 ? e5 : t4;
        r3 ??= t4.node_ops.setattr, W.checkOpExists(r3, 63);
        try {
          r3(i3, n4);
        } catch (e6) {
          throw e6 instanceof RangeError ? new W.ErrnoError(22) : e6;
        }
      }, chrdev_stream_ops: { open(e5) {
        e5.stream_ops = W.getDevice(e5.node.rdev).stream_ops, e5.stream_ops.open?.(e5);
      }, llseek() {
        throw new W.ErrnoError(70);
      } }, major: (e5) => e5 >> 8, minor: (e5) => e5 & 255, makedev: (e5, t4) => e5 << 8 | t4, registerDevice(e5, t4) {
        W.devices[e5] = { stream_ops: t4 };
      }, getDevice: (e5) => W.devices[e5], getMounts(e5) {
        for (var t4 = [], n4 = [e5]; n4.length; ) {
          var r3 = n4.pop();
          t4.push(r3), n4.push(...r3.mounts);
        }
        return t4;
      }, syncfs(e5, t4) {
        typeof e5 == `function` && (t4 = e5, e5 = false), W.syncFSRequests++, W.syncFSRequests > 1 && d2(`warning: ${W.syncFSRequests} FS.syncfs operations in flight at once, probably just doing extra work`);
        var n4 = W.getMounts(W.root.mount), r3 = 0;
        function i3(e6) {
          return W.syncFSRequests--, t4(e6);
        }
        function a3(e6) {
          if (e6) return a3.errored ? void 0 : (a3.errored = true, i3(e6));
          ++r3 >= n4.length && i3(null);
        }
        for (var o3 of n4) o3.type.syncfs ? o3.type.syncfs(o3, e5, a3) : a3(null);
      }, mount(e5, t4, n4) {
        var r3 = n4 === `/`, i3 = !n4, a3;
        if (r3 && W.root) throw new W.ErrnoError(10);
        if (!r3 && !i3) {
          var o3 = W.lookupPath(n4, { follow_mount: false });
          if (n4 = o3.path, a3 = o3.node, W.isMountpoint(a3)) throw new W.ErrnoError(10);
          if (!W.isDir(a3.mode)) throw new W.ErrnoError(54);
        }
        var s3 = { type: e5, opts: t4, mountpoint: n4, mounts: [] }, c3 = e5.mount(s3);
        return c3.mount = s3, s3.root = c3, r3 ? W.root = c3 : a3 && (a3.mounted = s3, a3.mount && a3.mount.mounts.push(s3)), c3;
      }, unmount(e5) {
        var t4 = W.lookupPath(e5, { follow_mount: false });
        if (!W.isMountpoint(t4.node)) throw new W.ErrnoError(28);
        var n4 = t4.node, r3 = n4.mounted, i3 = W.getMounts(r3);
        for (var [a3, o3] of Object.entries(W.nameTable)) for (; o3; ) {
          var s3 = o3.name_next;
          i3.includes(o3.mount) && W.destroyNode(o3), o3 = s3;
        }
        n4.mounted = null;
        var c3 = n4.mount.mounts.indexOf(r3);
        n4.mount.mounts.splice(c3, 1);
      }, lookup(e5, t4) {
        return e5.node_ops.lookup(e5, t4);
      }, mknod(e5, t4, n4) {
        var r3 = W.lookupPath(e5, { parent: true }).node, i3 = M2.basename(e5);
        if (!i3) throw new W.ErrnoError(28);
        if (i3 === `.` || i3 === `..`) throw new W.ErrnoError(20);
        var a3 = W.mayCreate(r3, i3);
        if (a3) throw new W.ErrnoError(a3);
        if (!r3.node_ops.mknod) throw new W.ErrnoError(63);
        return r3.node_ops.mknod(r3, i3, t4, n4);
      }, statfs(e5) {
        return W.statfsNode(W.lookupPath(e5, { follow: true }).node);
      }, statfsStream(e5) {
        return W.statfsNode(e5.node);
      }, statfsNode(e5) {
        var t4 = { bsize: 4096, frsize: 4096, blocks: 1e6, bfree: 5e5, bavail: 5e5, files: W.nextInode, ffree: W.nextInode - 1, fsid: 42, flags: 2, namelen: 255 };
        return e5.node_ops.statfs && Object.assign(t4, e5.node_ops.statfs(e5.mount.opts.root)), t4;
      }, create(e5, t4 = 438) {
        return t4 &= 4095, t4 |= 32768, W.mknod(e5, t4, 0);
      }, mkdir(e5, t4 = 511) {
        return t4 &= 1023, t4 |= 16384, W.mknod(e5, t4, 0);
      }, mkdirTree(e5, t4) {
        var n4 = e5.split(`/`), r3 = ``;
        for (var i3 of n4) if (i3) {
          (r3 || M2.isAbs(e5)) && (r3 += `/`), r3 += i3;
          try {
            W.mkdir(r3, t4);
          } catch (e6) {
            if (e6.errno != 20) throw e6;
          }
        }
      }, mkdev(e5, t4, n4) {
        return n4 === void 0 && (n4 = t4, t4 = 438), t4 |= 8192, W.mknod(e5, t4, n4);
      }, symlink(e5, t4) {
        if (!F2.resolve(e5)) throw new W.ErrnoError(44);
        var n4 = W.lookupPath(t4, { parent: true }).node;
        if (!n4) throw new W.ErrnoError(44);
        var r3 = M2.basename(t4), i3 = W.mayCreate(n4, r3);
        if (i3) throw new W.ErrnoError(i3);
        if (!n4.node_ops.symlink) throw new W.ErrnoError(63);
        return n4.node_ops.symlink(n4, r3, e5);
      }, link(e5, t4, n4) {
        var r3 = W.lookupPath(t4, { parent: true }).node;
        if (!r3) throw new W.ErrnoError(44);
        var i3 = M2.basename(t4), a3 = W.mayCreate(r3, i3);
        if (a3) throw new W.ErrnoError(a3);
        if (!r3.node_ops.link) throw new W.ErrnoError(34);
        return r3.node_ops.link(r3, i3, e5, n4);
      }, rename(e5, t4) {
        var n4 = M2.dirname(e5), r3 = M2.dirname(t4), i3 = M2.basename(e5), a3 = M2.basename(t4), o3 = W.lookupPath(e5, { parent: true }), s3 = o3.node, c3;
        if (o3 = W.lookupPath(t4, { parent: true }), c3 = o3.node, !s3 || !c3) throw new W.ErrnoError(44);
        if (s3.mount !== c3.mount) throw new W.ErrnoError(75);
        var l3 = W.lookupNode(s3, i3), u3 = F2.relative(e5, r3);
        if (u3.charAt(0) !== `.`) throw new W.ErrnoError(28);
        if (u3 = F2.relative(t4, n4), u3.charAt(0) !== `.`) throw new W.ErrnoError(55);
        var d3;
        try {
          d3 = W.lookupNode(c3, a3);
        } catch {
        }
        if (l3 !== d3) {
          var f3 = W.isDir(l3.mode), p3 = W.mayDelete(s3, i3, f3);
          if (p3 || (p3 = d3 ? W.mayDelete(c3, a3, f3) : W.mayCreate(c3, a3), p3)) throw new W.ErrnoError(p3);
          if (!s3.node_ops.rename) throw new W.ErrnoError(63);
          if (W.isMountpoint(l3) || d3 && W.isMountpoint(d3)) throw new W.ErrnoError(10);
          if (c3 !== s3 && (p3 = W.nodePermissions(s3, `w`), p3)) throw new W.ErrnoError(p3);
          W.hashRemoveNode(l3);
          try {
            s3.node_ops.rename(l3, c3, a3), l3.parent = c3;
          } catch (e6) {
            throw e6;
          } finally {
            W.hashAddNode(l3);
          }
        }
      }, rmdir(e5) {
        var t4 = W.lookupPath(e5, { parent: true }).node, n4 = M2.basename(e5), r3 = W.lookupNode(t4, n4), i3 = W.mayDelete(t4, n4, true);
        if (i3) throw new W.ErrnoError(i3);
        if (!t4.node_ops.rmdir) throw new W.ErrnoError(63);
        if (W.isMountpoint(r3)) throw new W.ErrnoError(10);
        t4.node_ops.rmdir(t4, n4), W.destroyNode(r3);
      }, readdir(e5) {
        var t4 = W.lookupPath(e5, { follow: true }).node;
        return W.checkOpExists(t4.node_ops.readdir, 54)(t4);
      }, unlink(e5) {
        var t4 = W.lookupPath(e5, { parent: true }).node;
        if (!t4) throw new W.ErrnoError(44);
        var n4 = M2.basename(e5), r3 = W.lookupNode(t4, n4), i3 = W.mayDelete(t4, n4, false);
        if (i3) throw new W.ErrnoError(i3);
        if (!t4.node_ops.unlink) throw new W.ErrnoError(63);
        if (W.isMountpoint(r3)) throw new W.ErrnoError(10);
        t4.node_ops.unlink(t4, n4), W.destroyNode(r3);
      }, readlink(e5) {
        var t4 = W.lookupPath(e5).node;
        if (!t4) throw new W.ErrnoError(44);
        if (!t4.node_ops.readlink) throw new W.ErrnoError(28);
        return t4.node_ops.readlink(t4);
      }, stat(e5, t4) {
        var n4 = W.lookupPath(e5, { follow: !t4 }).node;
        return W.checkOpExists(n4.node_ops.getattr, 63)(n4);
      }, fstat(e5) {
        var t4 = W.getStreamChecked(e5), n4 = t4.node, r3 = t4.stream_ops.getattr, i3 = r3 ? t4 : n4;
        return r3 ??= n4.node_ops.getattr, W.checkOpExists(r3, 63), r3(i3);
      }, lstat(e5) {
        return W.stat(e5, true);
      }, doChmod(e5, t4, n4, r3) {
        W.doSetAttr(e5, t4, { mode: n4 & 4095 | t4.mode & -4096, ctime: Date.now(), dontFollow: r3 });
      }, chmod(e5, t4, n4) {
        var r3 = typeof e5 == `string` ? W.lookupPath(e5, { follow: !n4 }).node : e5;
        W.doChmod(null, r3, t4, n4);
      }, lchmod(e5, t4) {
        W.chmod(e5, t4, true);
      }, fchmod(e5, t4) {
        var n4 = W.getStreamChecked(e5);
        W.doChmod(n4, n4.node, t4, false);
      }, doChown(e5, t4, n4) {
        W.doSetAttr(e5, t4, { timestamp: Date.now(), dontFollow: n4 });
      }, chown(e5, t4, n4, r3) {
        var i3 = typeof e5 == `string` ? W.lookupPath(e5, { follow: !r3 }).node : e5;
        W.doChown(null, i3, r3);
      }, lchown(e5, t4, n4) {
        W.chown(e5, t4, n4, true);
      }, fchown(e5, t4, n4) {
        var r3 = W.getStreamChecked(e5);
        W.doChown(r3, r3.node, false);
      }, doTruncate(e5, t4, n4) {
        if (W.isDir(t4.mode)) throw new W.ErrnoError(31);
        if (!W.isFile(t4.mode)) throw new W.ErrnoError(28);
        var r3 = W.nodePermissions(t4, `w`);
        if (r3) throw new W.ErrnoError(r3);
        W.doSetAttr(e5, t4, { size: n4, timestamp: Date.now() });
      }, truncate(e5, t4) {
        if (t4 < 0) throw new W.ErrnoError(28);
        var n4 = typeof e5 == `string` ? W.lookupPath(e5, { follow: true }).node : e5;
        W.doTruncate(null, n4, t4);
      }, ftruncate(e5, t4) {
        var n4 = W.getStreamChecked(e5);
        if (t4 < 0 || !(n4.flags & 2097155)) throw new W.ErrnoError(28);
        W.doTruncate(n4, n4.node, t4);
      }, utime(e5, t4, n4, r3) {
        var i3 = W.lookupPath(e5, { follow: !r3 });
        W.doSetAttr(null, i3.node, { atime: t4, mtime: n4, dontFollow: r3 });
      }, open(e5, t4, n4 = 438) {
        if (e5 === ``) throw new W.ErrnoError(44);
        t4 = de(t4), n4 = t4 & 64 ? n4 & 4095 | 32768 : 0;
        var r3, i3;
        if (typeof e5 == `object`) r3 = e5;
        else {
          i3 = e5.endsWith(`/`);
          var a3 = W.lookupPath(e5, { follow: !(t4 & 131072), noent_okay: true });
          r3 = a3.node, e5 = a3.path;
        }
        var o3 = false;
        if (t4 & 64) {
          if (r3) {
            if (t4 & 128) throw new W.ErrnoError(20);
          } else if (i3) throw new W.ErrnoError(31);
          else r3 = W.mknod(e5, n4 | 511, 0), o3 = true;
        }
        if (!r3) throw new W.ErrnoError(44);
        if (W.isChrdev(r3.mode) && (t4 &= -513), t4 & 65536 && !W.isDir(r3.mode)) throw new W.ErrnoError(54);
        if (!o3) {
          var s3 = W.mayOpen(r3, t4);
          if (s3) throw new W.ErrnoError(s3);
        }
        t4 & 512 && !o3 && W.truncate(r3, 0), t4 &= -131713;
        var c3 = W.createStream({ node: r3, path: W.getPath(r3), flags: t4, seekable: true, position: 0, stream_ops: r3.stream_ops, ungotten: [], error: false });
        return c3.stream_ops.open && c3.stream_ops.open(c3), o3 && W.chmod(r3, n4 & 511), c3;
      }, close(e5) {
        if (W.isClosed(e5)) throw new W.ErrnoError(8);
        e5.getdents &&= null, e5.node?.notifyListeners(32);
        try {
          e5.stream_ops.close && e5.stream_ops.close(e5);
        } catch (e6) {
          throw e6;
        } finally {
          W.closeStream(e5.fd);
        }
        e5.fd = null;
      }, isClosed(e5) {
        return e5.fd === null;
      }, llseek(e5, t4, n4) {
        if (W.isClosed(e5)) throw new W.ErrnoError(8);
        if (!e5.seekable || !e5.stream_ops.llseek) throw new W.ErrnoError(70);
        if (n4 != 0 && n4 != 1 && n4 != 2) throw new W.ErrnoError(28);
        return e5.position = e5.stream_ops.llseek(e5, t4, n4), e5.ungotten = [], e5.position;
      }, read(e5, t4, n4, r3, i3) {
        if (r3 < 0 || i3 < 0) throw new W.ErrnoError(28);
        if (W.isClosed(e5) || (e5.flags & 2097155) == 1) throw new W.ErrnoError(8);
        if (W.isDir(e5.node.mode)) throw new W.ErrnoError(31);
        if (!e5.stream_ops.read) throw new W.ErrnoError(28);
        var a3 = i3 !== void 0;
        if (!a3) i3 = e5.position;
        else if (!e5.seekable) throw new W.ErrnoError(70);
        var o3 = e5.stream_ops.read(e5, t4, n4, r3, i3);
        return a3 || (e5.position += o3), o3;
      }, write(e5, t4, n4, r3, i3, a3) {
        if (r3 < 0 || i3 < 0) throw new W.ErrnoError(28);
        if (W.isClosed(e5) || !(e5.flags & 2097155)) throw new W.ErrnoError(8);
        if (W.isDir(e5.node.mode)) throw new W.ErrnoError(31);
        if (!e5.stream_ops.write) throw new W.ErrnoError(28);
        e5.seekable && e5.flags & 1024 && W.llseek(e5, 0, 2);
        var o3 = i3 !== void 0;
        if (!o3) i3 = e5.position;
        else if (!e5.seekable) throw new W.ErrnoError(70);
        var s3 = e5.stream_ops.write(e5, t4, n4, r3, i3, a3);
        return o3 || (e5.position += s3), s3;
      }, mmap(e5, t4, n4, r3, i3) {
        if (r3 & 2 && !(i3 & 2) && (e5.flags & 2097155) != 2 || (e5.flags & 2097155) == 1) throw new W.ErrnoError(2);
        if (!e5.stream_ops.mmap) throw new W.ErrnoError(43);
        if (!t4) throw new W.ErrnoError(28);
        return e5.stream_ops.mmap(e5, t4, n4, r3, i3);
      }, msync(e5, t4, n4, r3, i3) {
        return e5.stream_ops.msync ? e5.stream_ops.msync(e5, t4, n4, r3, i3) : 0;
      }, ioctl(e5, t4, n4) {
        if (!e5.stream_ops.ioctl) throw new W.ErrnoError(59);
        return e5.stream_ops.ioctl(e5, t4, n4);
      }, readFile(e5, t4 = {}) {
        t4.flags = t4.flags ?? 0, t4.encoding = t4.encoding ?? `binary`, t4.encoding !== `utf8` && t4.encoding !== `binary` && g2(`Invalid encoding type "${t4.encoding}"`);
        var n4 = W.open(e5, t4.flags), r3 = W.stat(e5).size, i3 = new Uint8Array(r3);
        return W.read(n4, i3, 0, r3, 0), t4.encoding === `utf8` && (i3 = I(i3)), W.close(n4), i3;
      }, writeFile(e5, t4, n4 = {}) {
        n4.flags = n4.flags ?? 577;
        var r3 = W.open(e5, n4.flags, n4.mode);
        t4 = fe(t4), W.write(r3, t4, 0, t4.byteLength, void 0, n4.canOwn), W.close(r3);
      }, cwd: () => W.currentPath, chdir(e5) {
        var t4 = W.lookupPath(e5, { follow: true });
        if (t4.node === null) throw new W.ErrnoError(44);
        if (!W.isDir(t4.node.mode)) throw new W.ErrnoError(54);
        var n4 = W.nodePermissions(t4.node, `x`);
        if (n4) throw new W.ErrnoError(n4);
        W.currentPath = t4.path;
      }, createDefaultDirectories() {
        W.mkdir(`/tmp`), W.mkdir(`/home`), W.mkdir(`/home/web_user`);
      }, createDefaultDevices() {
        W.mkdir(`/dev`), W.registerDevice(W.makedev(1, 3), { read: () => 0, write: (e6, t5, n5, r3, i3) => r3, llseek: () => 0 }), W.mkdev(`/dev/null`, W.makedev(1, 3)), B.register(W.makedev(5, 0), B.default_tty_ops), B.register(W.makedev(6, 0), B.default_tty1_ops), W.mkdev(`/dev/tty`, W.makedev(5, 0)), W.mkdev(`/dev/tty1`, W.makedev(6, 0));
        var e5 = /* @__PURE__ */ new Uint8Array(1024), t4 = 0, n4 = () => (t4 === 0 && (P2(e5), t4 = e5.byteLength), e5[--t4]);
        W.createDevice(`/dev`, `random`, n4), W.createDevice(`/dev`, `urandom`, n4), W.mkdir(`/dev/shm`), W.mkdir(`/dev/shm/tmp`);
      }, createSpecialDirectories() {
        W.mkdir(`/proc`);
        var e5 = W.mkdir(`/proc/self`);
        W.mkdir(`/proc/self/fd`), W.mount({ mount() {
          var t4 = W.createNode(e5, `fd`, 16895, 73);
          return t4.stream_ops = { llseek: H.stream_ops.llseek }, t4.node_ops = { lookup(e6, t5) {
            var n4 = +t5, r3 = W.getStreamChecked(n4), i3 = { parent: null, mount: { mountpoint: `fake` }, node_ops: { readlink: () => r3.path }, id: n4 + 1 };
            return i3.parent = i3, i3;
          }, readdir() {
            return Array.from(W.streams.entries()).filter(([e6, t5]) => t5).map(([e6, t5]) => e6.toString());
          } }, t4;
        } }, {}, `/proc/self/fd`);
      }, createStandardStreams(e5, t4, n4) {
        e5 ? W.createDevice(`/dev`, `stdin`, e5) : W.symlink(`/dev/tty`, `/dev/stdin`), t4 ? W.createDevice(`/dev`, `stdout`, null, t4) : W.symlink(`/dev/tty`, `/dev/stdout`), n4 ? W.createDevice(`/dev`, `stderr`, null, n4) : W.symlink(`/dev/tty1`, `/dev/stderr`), W.open(`/dev/stdin`, 0), W.open(`/dev/stdout`, 1), W.open(`/dev/stderr`, 1);
      }, staticInit() {
        W.nameTable = Array(4096), W.mount(H, {}, `/`), W.createDefaultDirectories(), W.createDefaultDevices(), W.createSpecialDirectories(), W.filesystems = { MEMFS: H };
      }, init(e5, t4, n4) {
        W.initialized = true, W.createStandardStreams(e5, t4, n4);
      }, quit() {
        W.initialized = false;
        for (var e5 of W.streams) e5 && W.close(e5);
      }, findObject(e5, t4) {
        var n4 = W.analyzePath(e5, t4);
        return n4.exists ? n4.object : null;
      }, analyzePath(e5, t4) {
        try {
          var n4 = W.lookupPath(e5, { follow: !t4 });
          e5 = n4.path;
        } catch {
        }
        var r3 = { isRoot: false, exists: false, error: 0, name: null, path: null, object: null, parentExists: false, parentPath: null, parentObject: null };
        try {
          var n4 = W.lookupPath(e5, { parent: true });
          r3.parentExists = true, r3.parentPath = n4.path, r3.parentObject = n4.node, r3.name = M2.basename(e5), n4 = W.lookupPath(e5, { follow: !t4 }), r3.exists = true, r3.path = n4.path, r3.object = n4.node, r3.name = n4.node.name, r3.isRoot = n4.path === `/`;
        } catch (e6) {
          r3.error = e6.errno;
        }
        return r3;
      }, createPath(e5, t4, n4, r3) {
        e5 = typeof e5 == `string` ? e5 : W.getPath(e5);
        for (var i3 = t4.split(`/`).reverse(); i3.length; ) {
          var a3 = i3.pop();
          if (a3) {
            var o3 = M2.join2(e5, a3);
            try {
              W.mkdir(o3);
            } catch (e6) {
              if (e6.errno != 20) throw e6;
            }
            e5 = o3;
          }
        }
        return o3;
      }, createFile(e5, t4, n4, r3, i3) {
        var a3 = M2.join2(typeof e5 == `string` ? e5 : W.getPath(e5), t4), o3 = pe(r3, i3);
        return W.create(a3, o3);
      }, createDataFile(e5, t4, n4, r3, i3, a3) {
        var o3 = t4;
        e5 && (e5 = typeof e5 == `string` ? e5 : W.getPath(e5), o3 = t4 ? M2.join2(e5, t4) : e5);
        var s3 = pe(r3, i3), c3 = W.create(o3, s3);
        if (n4) {
          n4 = fe(n4), W.chmod(c3, s3 | 146);
          var l3 = W.open(c3, 577);
          W.write(l3, n4, 0, n4.length, 0, a3), W.close(l3), W.chmod(c3, s3);
        }
      }, createDevice(e5, t4, n4, r3) {
        var i3 = M2.join2(typeof e5 == `string` ? e5 : W.getPath(e5), t4), a3 = pe(!!n4, !!r3);
        W.createDevice.major ??= 64;
        var o3 = W.makedev(W.createDevice.major++, 0);
        return W.registerDevice(o3, { open(e6) {
          e6.seekable = false;
        }, close(e6) {
          r3?.buffer?.length && r3(10);
        }, read(e6, t5, r4, i4, a4) {
          for (var o4 = 0, s3 = 0; s3 < i4; s3++) {
            var c3;
            try {
              c3 = n4();
            } catch {
              throw new W.ErrnoError(29);
            }
            if (c3 === void 0 && o4 === 0) throw new W.ErrnoError(6);
            if (c3 == null) break;
            o4++, t5[r4 + s3] = c3;
          }
          return o4 && (e6.node.atime = Date.now()), o4;
        }, write(e6, t5, n5, i4, a4) {
          for (var o4 = 0; o4 < i4; o4++) try {
            r3(t5[n5 + o4]);
          } catch {
            throw new W.ErrnoError(29);
          }
          return i4 && (e6.node.mtime = e6.node.ctime = Date.now()), o4;
        } }), W.mkdev(i3, a3, o3);
      }, forceLoadFile(e5) {
        if (e5.isDevice || e5.isFolder || e5.link || e5.contents) return true;
        if (globalThis.XMLHttpRequest) g2(`Lazy loading should have been performed (contents set) in createLazyFile, but it was not. Lazy loading only works in web workers. Use --embed-file or --preload-file in emcc on the main thread.`);
        else try {
          e5.contents = l2(e5.url);
        } catch {
          throw new W.ErrnoError(29);
        }
      }, createLazyFile(e5, t4, n4, r3, a3) {
        class o3 {
          lengthKnown = false;
          chunks = [];
          get(e6) {
            if (!(e6 > this.length - 1 || e6 < 0)) {
              var t5 = e6 % this.chunkSize, n5 = e6 / this.chunkSize | 0;
              return this.getter(n5)[t5];
            }
          }
          setDataGetter(e6) {
            this.getter = e6;
          }
          cacheLength() {
            var e6 = new XMLHttpRequest();
            e6.open(`HEAD`, n4, false), e6.send(null), e6.status >= 200 && e6.status < 300 || e6.status === 304 || g2(`Couldn't load ${n4}. Status: ${e6.status}`);
            var t5 = Number(e6.getResponseHeader(`Content-length`)), r4, i3 = (r4 = e6.getResponseHeader(`Accept-Ranges`)) && r4 === `bytes`, a4 = (r4 = e6.getResponseHeader(`Content-Encoding`)) && r4 === `gzip`, o4 = 1048576;
            i3 || (o4 = t5);
            var s4 = (e7, r5) => {
              e7 > r5 && g2(`invalid range (${e7}, ${r5}) or no bytes requested!`), r5 > t5 - 1 && g2(`only ${t5} bytes available! programmer error!`);
              var i4 = new XMLHttpRequest();
              return i4.open(`GET`, n4, false), t5 !== o4 && i4.setRequestHeader(`Range`, `bytes=${e7}-${r5}`), i4.responseType = `arraybuffer`, i4.overrideMimeType && i4.overrideMimeType(`text/plain; charset=x-user-defined`), i4.send(null), i4.status >= 200 && i4.status < 300 || i4.status === 304 || g2(`Couldn't load ${n4}. Status: ${i4.status}`), i4.response === void 0 ? z(i4.responseText ?? ``, true) : new Uint8Array(i4.response || []);
            }, c4 = this;
            c4.setDataGetter((e7) => {
              var n5 = e7 * o4, r5 = (e7 + 1) * o4 - 1;
              return r5 = Math.min(r5, t5 - 1), c4.chunks[e7] === void 0 && (c4.chunks[e7] = s4(n5, r5)), c4.chunks[e7] === void 0 && g2(`doXHR failed!`), c4.chunks[e7];
            }), (a4 || !t5) && (o4 = t5 = 1, t5 = this.getter(0).length, o4 = t5, u2(`LazyFiles on gzip forces download of the whole file when length is accessed`)), this._length = t5, this._chunkSize = o4, this.lengthKnown = true;
          }
          get length() {
            return this.lengthKnown || this.cacheLength(), this._length;
          }
          get chunkSize() {
            return this.lengthKnown || this.cacheLength(), this._chunkSize;
          }
        }
        if (globalThis.XMLHttpRequest) {
          i2 || g2(`Cannot do synchronous binary XHRs outside webworkers in modern browsers. Use --embed-file or --preload-file in emcc`);
          var s3 = { isDevice: false, contents: new o3() };
        } else var s3 = { isDevice: false, url: n4 };
        var c3 = W.createFile(e5, t4, s3, r3, a3);
        s3.contents ? c3.contents = s3.contents : s3.url && (c3.contents = null, c3.url = s3.url), Object.defineProperties(c3, { usedBytes: { get: function() {
          return this.contents.length;
        } } });
        var l3 = {};
        for (let [e6, t5] of Object.entries(c3.stream_ops)) l3[e6] = (...e7) => (W.forceLoadFile(c3), t5(...e7));
        function d3(e6, t5, n5, r4, i3) {
          var a4 = e6.node.contents;
          if (i3 >= a4.length) return 0;
          var o4 = Math.min(a4.length - i3, r4);
          if (a4.slice) for (var s4 = 0; s4 < o4; s4++) t5[n5 + s4] = a4[i3 + s4];
          else for (var s4 = 0; s4 < o4; s4++) t5[n5 + s4] = a4.get(i3 + s4);
          return o4;
        }
        return l3.read = (e6, t5, n5, r4, i3) => (W.forceLoadFile(c3), d3(e6, t5, n5, r4, i3)), l3.mmap = (e6, t5, n5, r4, i3) => {
          W.forceLoadFile(c3);
          var a4 = ue(t5);
          if (!a4) throw new W.ErrnoError(48);
          return d3(e6, C2, a4, t5, n5), { ptr: a4, allocated: true };
        }, c3.stream_ops = l3, c3;
      } }, G = (e5, t4, n4) => e5 ? I(V, e5, t4, n4) : ``, K, q = { currentUmask: 18, calculateAt(e5, t4, n4) {
        if (M2.isAbs(t4)) return t4;
        var r3 = e5 === -100 ? W.cwd() : q.getStreamFromFD(e5).path;
        if (t4.length == 0) {
          if (!n4) throw new W.ErrnoError(44);
          return r3;
        }
        return r3 + `/` + t4;
      }, writeStat(e5, t4) {
        E2[e5 >> 2] = t4.dev, E2[e5 + 4 >> 2] = t4.mode, E2[e5 + 8 >> 2] = t4.nlink, E2[e5 + 12 >> 2] = t4.uid, E2[e5 + 16 >> 2] = t4.gid, E2[e5 + 20 >> 2] = t4.rdev, K[e5 + 24 >> 3] = BigInt(t4.size), k2[e5 + 32 >> 2] = 4096, k2[e5 + 36 >> 2] = t4.blocks;
        var n4 = t4.atime.getTime(), r3 = t4.mtime.getTime(), i3 = t4.ctime.getTime();
        return K[e5 + 40 >> 3] = BigInt(Math.floor(n4 / 1e3)), E2[e5 + 48 >> 2] = n4 % 1e3 * 1e3 * 1e3, K[e5 + 56 >> 3] = BigInt(Math.floor(r3 / 1e3)), E2[e5 + 64 >> 2] = r3 % 1e3 * 1e3 * 1e3, K[e5 + 72 >> 3] = BigInt(Math.floor(i3 / 1e3)), E2[e5 + 80 >> 2] = i3 % 1e3 * 1e3 * 1e3, K[e5 + 88 >> 3] = BigInt(t4.ino), 0;
      }, writeStatFs(e5, t4) {
        E2[e5 + 4 >> 2] = t4.bsize, E2[e5 + 60 >> 2] = t4.bsize, K[e5 + 8 >> 3] = BigInt(t4.blocks), K[e5 + 16 >> 3] = BigInt(t4.bfree), K[e5 + 24 >> 3] = BigInt(t4.bavail), K[e5 + 32 >> 3] = BigInt(t4.files), K[e5 + 40 >> 3] = BigInt(t4.ffree), E2[e5 + 48 >> 2] = t4.fsid, E2[e5 + 64 >> 2] = t4.flags, E2[e5 + 56 >> 2] = t4.namelen;
      }, doMsync(e5, t4, n4, r3, i3) {
        if (!W.isFile(t4.node.mode)) throw new W.ErrnoError(43);
        if (r3 & 2) return 0;
        var a3 = V.subarray(e5, e5 + n4);
        W.msync(t4, a3, i3, n4, r3);
      }, getStreamFromFD(e5) {
        return W.getStreamChecked(e5);
      }, varargs: void 0, getStr(e5) {
        return G(e5);
      } }, J;
      function Ee(e5, t4, n4) {
        q.varargs = n4;
        try {
          var r3 = q.getStreamFromFD(e5);
          switch (t4) {
            case 0:
              var i3 = A2();
              if (i3 < 0) return -28;
              for (; W.streams[i3]; ) i3++;
              return W.dupStream(r3, i3).fd;
            case 1:
            case 2:
              return 0;
            case 3:
              return r3.flags;
            case 4:
              var i3 = A2(), a3 = 289792;
              return r3.flags = r3.flags & ~a3 | i3 & a3, 0;
            case 12:
              var i3 = j2(), o3 = 0;
              return J[i3 + o3 >> 1] = 2, 0;
            case 13:
            case 14:
              return 0;
          }
          return -28;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return -e6.errno;
        }
      }
      function De(e5, t4, n4) {
        q.varargs = n4;
        try {
          var r3 = q.getStreamFromFD(e5);
          switch (t4) {
            case 21509:
              return r3.tty ? 0 : -59;
            case 21505:
              if (!r3.tty) return -59;
              if (r3.tty.ops.ioctl_tcgets) {
                var i3 = r3.tty.ops.ioctl_tcgets(r3), a3 = j2();
                k2[a3 >> 2] = i3.c_iflag || 0, k2[a3 + 4 >> 2] = i3.c_oflag || 0, k2[a3 + 8 >> 2] = i3.c_cflag || 0, k2[a3 + 12 >> 2] = i3.c_lflag || 0;
                for (var o3 = 0; o3 < 32; o3++) C2[a3 + o3 + 17] = i3.c_cc[o3] || 0;
                return 0;
              }
              return 0;
            case 21510:
            case 21511:
            case 21512:
              return r3.tty ? 0 : -59;
            case 21506:
            case 21507:
            case 21508:
              if (!r3.tty) return -59;
              if (r3.tty.ops.ioctl_tcsets) {
                for (var a3 = j2(), s3 = k2[a3 >> 2], c3 = k2[a3 + 4 >> 2], l3 = k2[a3 + 8 >> 2], u3 = k2[a3 + 12 >> 2], d3 = [], o3 = 0; o3 < 32; o3++) d3.push(C2[a3 + o3 + 17]);
                return r3.tty.ops.ioctl_tcsets(r3.tty, t4, { c_iflag: s3, c_oflag: c3, c_cflag: l3, c_lflag: u3, c_cc: d3 });
              }
              return 0;
            case 21519:
              if (!r3.tty) return -59;
              var a3 = j2();
              return k2[a3 >> 2] = 0, 0;
            case 21520:
              return r3.tty ? -28 : -59;
            case 21537:
            case 21531:
              var a3 = j2();
              return W.ioctl(r3, t4, a3);
            case 21523:
              if (!r3.tty) return -59;
              if (r3.tty.ops.ioctl_tiocgwinsz) {
                var f3 = r3.tty.ops.ioctl_tiocgwinsz(r3.tty), a3 = j2();
                J[a3 >> 1] = f3[0], J[a3 + 2 >> 1] = f3[1];
              }
              return 0;
            case 21524:
              return r3.tty ? 0 : -59;
            case 21515:
              return r3.tty ? 0 : -59;
            default:
              return -28;
          }
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return -e6.errno;
        }
      }
      function Oe(e5, t4, n4, r3) {
        q.varargs = r3;
        try {
          t4 = q.getStr(t4), t4 = q.calculateAt(e5, t4);
          var i3 = r3 ? A2() : 0;
          return n4 & 64 && (i3 &= ~q.currentUmask), W.open(t4, n4, i3).fd;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return -e6.errno;
        }
      }
      function ke(e5) {
        try {
          return e5 = q.getStr(e5), W.rmdir(e5), 0;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return -e6.errno;
        }
      }
      function Ae(e5, t4, n4) {
        try {
          if (t4 = q.getStr(t4), t4 = q.calculateAt(e5, t4), !n4) W.unlink(t4);
          else if (n4 === 512) W.rmdir(t4);
          else return -28;
          return 0;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return -e6.errno;
        }
      }
      var je = () => g2(``), Me = 9007199254740992, Ne = -9007199254740992, Y = (e5) => e5 < Ne || e5 > Me ? NaN : Number(e5);
      function Pe(e5, t4, n4, r3, i3, a3) {
        a3 = Y(a3);
        try {
          var o3 = q.getStreamFromFD(i3);
          n4 & 2 && q.doMsync(e5, o3, t4, r3, a3);
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return -e6.errno;
        }
      }
      var Fe = (e5, t4, n4) => oe(e5, V, t4, n4), Ie = () => performance.now(), Le = () => Date.now(), Re = 1, ze = (e5) => e5 >= 0 && e5 <= 3;
      function Be(e5, t4, n4) {
        if (t4 = Y(t4), !ze(e5)) return 28;
        var r3;
        if (e5 === 0) r3 = Le();
        else if (Re) r3 = Ie();
        else return 52;
        var i3 = Math.round(r3 * 1e3 * 1e3);
        return K[n4 >> 3] = BigInt(i3), 0;
      }
      var Ve = () => 2147483648, He = (e5) => {
        var t4 = (e5 - Q.buffer.byteLength + 65535) / 65536 | 0;
        try {
          return Q.grow(t4), h2(), 1;
        } catch {
        }
      }, Ue = (e5) => {
        var t4 = V.length;
        e5 >>>= 0;
        var n4 = Ve();
        if (e5 > n4) return false;
        for (var r3 = 1; r3 <= 4; r3 *= 2) {
          var i3 = t4 * (1 + 0.2 / r3);
          if (i3 = Math.min(i3, e5 + 100663296), He(Math.min(n4, le(Math.max(e5, i3), 65536)))) return true;
        }
        return false;
      }, X = {}, We = () => a2, Z = () => {
        if (!Z.strings) {
          var e5 = { USER: `web_user`, LOGNAME: `web_user`, PATH: `/`, PWD: `/`, HOME: `/home/web_user`, LANG: (globalThis.navigator?.language ?? `C`).replace(`-`, `_`) + `.UTF-8`, _: We() };
          for (var t4 in X) X[t4] === void 0 ? delete e5[t4] : e5[t4] = X[t4];
          var n4 = [];
          for (var t4 in e5) n4.push(`${t4}=${e5[t4]}`);
          Z.strings = n4;
        }
        return Z.strings;
      }, Ge = (e5, t4) => {
        var n4 = 0, r3 = 0;
        for (var i3 of Z()) {
          var a3 = t4 + n4;
          E2[e5 + r3 >> 2] = a3, n4 += Fe(i3, a3, 1 / 0) + 1, r3 += 4;
        }
        return 0;
      }, Ke = (e5, t4) => {
        var n4 = Z();
        E2[e5 >> 2] = n4.length;
        var r3 = 0;
        for (var i3 of n4) r3 += R(i3) + 1;
        return E2[t4 >> 2] = r3, 0;
      };
      function qe(e5) {
        try {
          var t4 = q.getStreamFromFD(e5);
          return W.close(t4), 0;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return e6.errno;
        }
      }
      var Je = (e5, t4, n4, r3) => {
        for (var i3 = 0, a3 = 0; a3 < n4; a3++) {
          var o3 = E2[t4 >> 2], s3 = E2[t4 + 4 >> 2];
          t4 += 8;
          try {
            var c3 = W.read(e5, C2, o3, s3, r3);
          } catch (e6) {
            if (i3 > 0 && e6 instanceof W.ErrnoError && (e6.errno == 6 || e6.errno == 6)) break;
            throw e6;
          }
          if (c3 < 0) return -1;
          if (i3 += c3, c3 < s3) break;
          r3 !== void 0 && (r3 += c3);
        }
        return i3;
      };
      function Ye(e5, t4, n4, r3) {
        try {
          var i3 = Je(q.getStreamFromFD(e5), t4, n4);
          return E2[r3 >> 2] = i3, 0;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return e6.errno;
        }
      }
      function Xe(e5, t4, n4, r3) {
        t4 = Y(t4);
        try {
          if (isNaN(t4)) return 22;
          var i3 = q.getStreamFromFD(e5);
          return W.llseek(i3, t4, n4), K[r3 >> 3] = BigInt(i3.position), i3.getdents && t4 === 0 && n4 === 0 && (i3.getdents = null), 0;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return e6.errno;
        }
      }
      var Ze = (e5, t4, n4, r3) => {
        if (n4 == 1) return W.write(e5, C2, E2[t4 >> 2], E2[t4 + 4 >> 2], r3);
        for (var i3 = 0, a3 = 0, o3 = t4; a3 < n4; a3++, o3 += 8) i3 += E2[o3 + 4 >> 2];
        for (var s3 = new Uint8Array(i3), c3 = 0, a3 = 0; a3 < n4; a3++, t4 += 8) {
          var l3 = E2[t4 >> 2], u3 = E2[t4 + 4 >> 2];
          s3.set(V.subarray(l3, l3 + u3), c3), c3 += u3;
        }
        return W.write(e5, s3, 0, i3, r3);
      };
      function Qe(e5, t4, n4, r3) {
        try {
          var i3 = Ze(q.getStreamFromFD(e5), t4, n4);
          return E2[r3 >> 2] = i3, 0;
        } catch (e6) {
          if (W === void 0 || e6.name !== `ErrnoError`) throw e6;
          return e6.errno;
        }
      }
      var $e = (e5) => n3[`_` + e5], et = (e5, t4) => {
        C2.set(e5, t4);
      }, tt = (e5) => ot(e5), nt = (e5) => {
        var t4 = R(e5) + 1, n4 = tt(t4);
        return Fe(e5, n4, t4), n4;
      }, rt = (e5, t4, n4, r3, i3) => {
        var a3 = { string: (e6) => {
          var t5 = 0;
          return e6 != null && e6 !== 0 && (t5 = nt(e6)), t5;
        }, array: (e6) => {
          var t5 = tt(e6.length);
          return et(e6, t5), t5;
        } };
        function o3(e6) {
          return t4 === `string` ? G(e6) : t4 === `boolean` ? !!e6 : e6;
        }
        var s3 = $e(e5), c3 = [], l3 = 0;
        if (r3) for (var u3 = 0; u3 < r3.length; u3++) {
          var d3 = a3[n4[u3]];
          d3 ? (l3 === 0 && (l3 = T2()), c3[u3] = d3(r3[u3])) : c3[u3] = r3[u3];
        }
        var f3 = s3(...c3);
        function p3(e6) {
          return l3 !== 0 && w2(l3), o3(e6);
        }
        return f3 = p3(f3), f3;
      };
      W.createPreloadedFile = Te, W.preloadFile = we, W.staticInit(), n3.wasmBinary && (f2 = n3.wasmBinary), n3.ccall = rt, n3.cwrap = (e5, t4, n4, r3) => {
        var i3 = !n4 || n4.every((e6) => e6 === `number` || e6 === `boolean`);
        return t4 !== `string` && i3 && !r3 ? $e(e5) : (...i4) => rt(e5, t4, n4, i4, r3);
      }, n3.UTF8ToString = G;
      var it, at, ot, st, Q;
      function ct(e5) {
        n3._needle_last_error = e5.s, n3._needle_init = e5.t, n3._needle_reset = e5.u, n3._needle_stream_transcribe_process = e5.v, n3._needle_stream_transcribe_stop = e5.w, n3._needle_transcribe = e5.x, n3._needle_load = e5.y, n3._needle_models = e5.z, n3._needle_set_audio = e5.A, n3._needle_complete = e5.B, n3._needle_embed = e5.C, n3._free = e5.D, n3._malloc = e5.E, it = e5.F, at = e5.G, ot = e5.H, st = e5.I, Q = e5.q, e5.__indirect_function_table;
      }
      var lt = { a: O2, d: Ee, i: De, p: Oe, n: ke, o: Ae, e: je, f: Pe, l: Be, m: Ue, j: Ge, k: Ke, b: qe, h: Ye, g: Xe, c: Qe };
      async function ut() {
        U && await ve(), !p2 && ee2();
      }
      var $ = await S2();
      return await ut(), n3;
    };
  })();
  typeof e3 == `object` && typeof t2 == `object` ? (t2.exports = n2, t2.exports.default = n2) : typeof define == `function` && define.amd && define([], () => n2);
})))(), 1);
var l = class extends Error {
  code;
  name = `NeedleError`;
  constructor(e3, t2, n2) {
    super(t2, n2), this.code = e3;
  }
};
function u(e3) {
  return e3 instanceof Error ? e3.message : String(e3);
}
function d(e3, t2, n2, r2) {
  if (!Number.isSafeInteger(e3) || e3 < n2 || e3 > r2) throw new l(`INVALID_ARGUMENT`, `${t2} must be an integer between ${n2} and ${r2}.`);
  return e3;
}
var f = 16e3;
var p = [`en`, `de`, `fr`, `es`, `it`, `nl`, `pl`];
function m(e3) {
  throw new l(`INVALID_ARGUMENT`, e3);
}
function h(e3, t2) {
  d(t2, `sampleRate`, 8e3, 192e3), (!e3 || e3 > t2 * 30) && m(`Audio must contain between one sample and 30 seconds of sound.`);
}
function ee(e3) {
  let t2 = new DataView(e3.buffer, e3.byteOffset, e3.byteLength), n2 = (e4) => t2.getUint32(e4, false);
  (e3.length < 12 || n2(0) !== 1380533830 || n2(8) !== 1463899717) && m(`Expected WAV bytes or mono Float32Array samples. Decode compressed audio first.`);
  let r2 = t2.getUint32(4, true) + 8;
  (r2 > e3.length || r2 < 12) && m(`WAV data is truncated.`);
  let i2 = 0, a2 = 0, o2 = 0, s2 = 0, c2 = 0, l2 = 0, u2 = 0, d2 = 12;
  for (; d2 + 8 <= r2; ) {
    let e4 = n2(d2), f3 = t2.getUint32(d2 + 4, true), p3 = d2 + 8;
    p3 + f3 > r2 && m(`WAV chunk is truncated.`), e4 === 1718449184 ? ((i2 || f3 < 16) && m(`WAV format chunk is invalid.`), i2 = t2.getUint16(p3, true), a2 = t2.getUint16(p3 + 2, true), o2 = t2.getUint32(p3 + 4, true), c2 = t2.getUint16(p3 + 12, true), s2 = t2.getUint16(p3 + 14, true), i2 === 65534 && ((f3 < 40 || t2.getUint16(p3 + 16, true) < 22 || t2.getUint32(p3 + 28, true) !== 1048576 || t2.getUint32(p3 + 32, false) !== 2147483818 || t2.getUint32(p3 + 36, false) !== 3709809) && m(`Unsupported extensible WAV format.`), i2 = t2.getUint32(p3 + 24, true)), (!(i2 === 1 && [8, 16, 24, 32].includes(s2) || i2 === 3 && [32, 64].includes(s2)) || !a2 || a2 > 32 || c2 !== s2 / 8 * a2 || t2.getUint32(p3 + 8, true) !== o2 * c2) && m(`WAV must contain uncompressed PCM or IEEE float audio.`)) : e4 === 1684108385 && (l2 && m(`WAV must contain a single data chunk.`), l2 = p3, u2 = f3), d2 = p3 + f3 + f3 % 2;
  }
  (d2 !== r2 || !i2 || !l2 || u2 % c2) && m(`WAV is missing a valid format or data chunk.`);
  let f2 = u2 / c2;
  h(f2, o2);
  let p2 = new Float32Array(f2), ee2 = s2 / 8;
  for (let e4 = 0; e4 < f2; e4++) {
    let n3 = 0;
    for (let r3 = 0; r3 < a2; r3++) {
      let o3 = l2 + e4 * c2 + r3 * ee2, u3;
      u3 = i2 === 3 ? s2 === 32 ? t2.getFloat32(o3, true) : t2.getFloat64(o3, true) : s2 === 8 ? (t2.getUint8(o3) - 128) / 128 : s2 === 16 ? t2.getInt16(o3, true) / 32768 : s2 === 24 ? (t2.getUint8(o3) | t2.getUint8(o3 + 1) << 8 | t2.getInt8(o3 + 2) << 16) / 8388608 : t2.getInt32(o3, true) / 2147483648, (!Number.isFinite(u3) || Math.abs(u3) > 1) && m(`Audio samples must be finite numbers in [-1, 1].`), n3 += u3 / a2;
    }
    p2[e4] = n3;
  }
  return { samples: p2, sampleRate: o2 };
}
function g(e3, t2) {
  if (t2 === 16e3) return e3;
  let n2 = new Float32Array(Math.max(1, Math.round(e3.length * f / t2))), r2 = Math.min(1, f / t2) * 0.94, i2 = Math.ceil(16 / r2), a2 = /* @__PURE__ */ new Map();
  for (let o2 = 0; o2 < n2.length; o2++) {
    let s2 = o2 * t2, c2 = Math.floor(s2 / f), l2 = s2 % f, u2 = a2.get(l2);
    if (!u2) {
      u2 = new Float64Array(i2 * 2 + 1);
      for (let e4 = -i2; e4 <= i2; e4++) {
        let t3 = e4 - l2 / f, n3 = Math.PI * t3 * r2;
        u2[e4 + i2] = Math.abs(t3) > i2 ? 0 : (n3 === 0 ? r2 : Math.sin(n3) / (Math.PI * t3)) * (0.5 + 0.5 * Math.cos(Math.PI * t3 / i2));
      }
      a2.set(l2, u2);
    }
    let d2 = 0, p2 = 0;
    for (let t3 = -i2; t3 <= i2; t3++) {
      let n3 = c2 + t3;
      if (n3 < 0 || n3 >= e3.length) continue;
      let r3 = u2[t3 + i2];
      d2 += e3[n3] * r3, p2 += r3;
    }
    n2[o2] = Math.max(-1, Math.min(1, d2 / p2));
  }
  return n2;
}
function _(e3) {
  let t2;
  e3 instanceof Float32Array ? t2 = { samples: e3, sampleRate: f } : e3 instanceof Uint8Array || e3 instanceof ArrayBuffer ? t2 = ee(e3 instanceof Uint8Array ? e3 : new Uint8Array(e3)) : e3 && typeof e3 == `object` && e3.samples instanceof Float32Array ? t2 = e3 : m(`audio must be WAV bytes, a Float32Array, or { samples, sampleRate }.`), h(t2.samples.length, t2.sampleRate);
  for (let e4 of t2.samples) (!Number.isFinite(e4) || Math.abs(e4) > 1) && m(`Audio samples must be finite numbers in [-1, 1].`);
  return { samples: g(t2.samples, t2.sampleRate), durationInSeconds: t2.samples.length / t2.sampleRate };
}
function v(e3) {
  let t2 = new DataView(e3.buffer, e3.byteOffset, e3.byteLength), n2 = (e4) => {
    throw new l(`INVALID_MODEL`, `Invalid Needle 3 .cact model: ${e4}`);
  };
  (e3.length < 196 || t2.getUint32(0, true) !== 98642564) && n2(`wrong format tag or truncated header.`);
  let r2 = t2.getUint32(4, true), i2 = 196 + t2.getUint32(8, true) * 4;
  (!r2 || i2 + r2 * 44 > e3.length) && n2(`truncated tensor directory.`);
  for (let a2 = 0; a2 < r2; a2++) {
    let r3 = i2 + a2 * 44;
    t2.getBigUint64(r3 + 20, true) + t2.getBigUint64(r3 + 28, true) > BigInt(e3.length) && n2(`tensor ${a2} extends beyond the file.`);
  }
  if (e3[i2 + (r2 - 1) * 44] !== 4) return { calibrated: false };
  for (let a2 = 1; a2 <= 3; a2++) {
    let o2 = r2 - 2 - 6 * a2;
    if (o2 < 0) continue;
    let s2 = i2 + o2 * 44;
    if (e3[s2] !== 1 || e3[s2 + 1] !== 1 || t2.getUint32(s2 + 4, true) !== a2) continue;
    let c2 = Number(t2.getBigUint64(s2 + 20, true));
    t2.getBigUint64(s2 + 28, true) < BigInt(a2 * 2) && n2(`truncated head manifest.`);
    for (let e4 = 0; e4 < a2; e4++) if (t2.getUint16(c2 + e4 * 2, true) === 16384) return { calibrated: true };
    return { calibrated: false };
  }
  return { calibrated: false };
}
function y(e3) {
  if (!e3 || typeof e3 != `object`) return false;
  let t2 = e3;
  return typeof t2.name == `string` && t2.arguments !== null && typeof t2.arguments == `object` && !Array.isArray(t2.arguments);
}
function b(e3) {
  return typeof e3 == `number` && Number.isFinite(e3) && e3 >= 0;
}
function x(e3) {
  return Array.isArray(e3) && e3.every((e4) => e4 && typeof e4.word == `string` && b(e4.start) && b(e4.end) && e4.end >= e4.start && b(e4.probability) && e4.probability <= 1);
}
var te = class e2 {
  module;
  config;
  calibrated;
  #e;
  #t;
  constructor(e3, t2, n2) {
    this.module = e3, this.config = t2, this.calibrated = n2, this.#e = this.#r(t2.bufferSize);
  }
  static create(t2, n2, r2) {
    let { calibrated: i2 } = v(r2), a2 = new e2(t2, n2, i2), o2 = a2.#r(r2.length);
    if (t2.HEAPU8.set(r2, o2), t2._needle_load(o2, BigInt(r2.length)) < 0) throw a2.#a(`needle_load`);
    let s2 = n2.modelKind === `whistle`;
    if (!(t2._needle_models() & (s2 ? 2 : 1))) throw new l(`INVALID_MODEL`, `Expected ${s2 ? `Whistle speech` : `Needle text`} weights.`);
    return s2 || a2.#n(n2.toolsJson), a2;
  }
  #n(e3) {
    e3 !== this.#t && (this.#t = void 0, this.#i(this.config.system, (t2) => this.#i(e3, (e4) => {
      if (this.module._needle_init(t2, e4, 0) < 0) throw this.#a(`needle_init`);
    })), this.#t = e3);
  }
  #r(e3) {
    let t2 = this.module._malloc(e3);
    if (!t2) throw new l(`ENGINE_ERROR`, `Unable to allocate ${e3} bytes of WASM memory.`);
    return t2;
  }
  #i(e3, t2) {
    let n2 = new TextEncoder().encode(e3), r2 = this.#r(n2.length + 1);
    try {
      return this.module.HEAPU8.set(n2, r2), this.module.HEAPU8[r2 + n2.length] = 0, t2(r2);
    } finally {
      this.module._free(r2);
    }
  }
  #a(e3) {
    let t2 = this.module._needle_last_error(), n2 = t2 ? this.module.UTF8ToString(t2) : ``;
    return new l(`ENGINE_ERROR`, `${e3} failed${n2 ? `: ${n2}` : `.`}`);
  }
  #o() {
    let e3 = this.module.HEAPU8.subarray(this.#e, this.#e + this.config.bufferSize), t2 = e3.indexOf(0);
    if (t2 < 0) throw new l(`INVALID_RESPONSE`, `Output was truncated. Increase bufferSize.`);
    try {
      return JSON.parse(new TextDecoder().decode(e3.subarray(0, t2)));
    } catch (e4) {
      throw new l(`INVALID_RESPONSE`, `Engine returned invalid JSON. Increase bufferSize.`, { cause: e4 });
    }
  }
  complete(e3, t2, n2 = this.config.toolsJson) {
    return this.#n(n2), this.config.stateless && this.reset(), this.#i(e3, (e4) => {
      if (this.module.HEAPU8[this.#e] = 0, this.module._needle_complete(e4, 0, 0, t2, this.#e, this.config.bufferSize) < 0) throw this.#a(`needle_complete`);
      let n3 = this.#o();
      if (!n3 || typeof n3 != `object` || typeof n3.success != `boolean` || ![`call`, `respond`, `refuse`, `text`].includes(n3.type) || !Array.isArray(n3.function_calls) || !n3.function_calls.every(y) || n3.suppressed_calls !== void 0 && (!Array.isArray(n3.suppressed_calls) || !n3.suppressed_calls.every(y))) throw new l(`INVALID_RESPONSE`, `Engine returned an unexpected completion envelope.`);
      return n3.suppressed_calls ??= [], (!this.calibrated || typeof n3.confidence != `number` || !Number.isFinite(n3.confidence)) && (n3.confidence = null), n3.peak_ram_mb !== void 0 && (typeof n3.peak_ram_mb != `number` || !Number.isFinite(n3.peak_ram_mb) || n3.peak_ram_mb < 0) && (n3.peak_ram_mb = null), n3;
    });
  }
  transcribe(e3, t2) {
    let { samples: n2, durationInSeconds: r2 } = _(e3), i2 = this.#r(n2.byteLength);
    try {
      return this.module.HEAPU8.set(new Uint8Array(n2.buffer, n2.byteOffset, n2.byteLength), i2), this.#i(t2.language ?? ``, (e4) => this.#i(t2.keywords?.join(`
`) ?? ``, (a2) => {
        if (this.module.HEAPU8[this.#e] = 0, this.module._needle_transcribe(i2, n2.length, t2.language ? e4 : 0, t2.keywords?.length ? a2 : 0, +!!t2.wordTimestamps, this.#e, this.config.bufferSize) < 0) throw this.#a(`needle_transcribe`);
        let o2 = this.#o();
        if (!o2 || typeof o2 != `object` || typeof o2.text != `string` || o2.language !== `` && !p.includes(o2.language) || !b(o2.ttft_ms) || !b(o2.decode_tps) || o2.words !== void 0 && !x(o2.words)) throw new l(`INVALID_RESPONSE`, `Engine returned an unexpected transcription envelope.`);
        return { text: o2.text, language: o2.language, durationInSeconds: r2, timeToFirstTokenMs: o2.ttft_ms, tokensPerSecond: o2.decode_tps, ...o2.words === void 0 ? {} : { words: o2.words } };
      }));
    } finally {
      this.module._free(i2);
    }
  }
  streamTranscribe(e3, t2) {
    this.module.HEAPU8[this.#e] = 0;
    let n2;
    if (e3 === void 0) n2 = this.module._needle_stream_transcribe_stop(this.#e, this.config.bufferSize);
    else {
      if (!(e3 instanceof Float32Array)) throw new l(`INVALID_ARGUMENT`, `Stream chunks must be 16 kHz mono Float32Array samples.`);
      let { samples: r3 } = _(e3), i2 = this.#r(r3.byteLength);
      try {
        this.module.HEAPU8.set(new Uint8Array(r3.buffer, r3.byteOffset, r3.byteLength), i2), n2 = this.#i(t2.language ?? ``, (e4) => this.#i(t2.keywords?.join(`
`) ?? ``, (n3) => this.module._needle_stream_transcribe_process(i2, r3.length, t2.language ? e4 : 0, t2.keywords?.length ? n3 : 0, this.#e, this.config.bufferSize)));
      } finally {
        this.module._free(i2);
      }
    }
    if (n2 < 0) throw this.#a(`needle_stream_transcribe`);
    let r2 = this.#o();
    if (!r2 || typeof r2 != `object` || typeof r2.text != `string` || typeof r2.pending != `string` || !x(r2.words) || r2.language !== `` && !p.includes(r2.language) || !b(r2.received) || !b(r2.pass_ms)) throw new l(`INVALID_RESPONSE`, `Engine returned an unexpected streaming transcription envelope.`);
    return { text: r2.text, words: r2.words, pending: r2.pending, language: r2.language, received: r2.received, passMs: r2.pass_ms };
  }
  embed(e3) {
    return this.#i(e3, (e4) => this.#s(e4, 0, 0));
  }
  embedAudio(e3) {
    let { samples: t2 } = _(e3), n2 = this.#r(t2.byteLength);
    try {
      return this.module.HEAPU8.set(new Uint8Array(t2.buffer, t2.byteOffset, t2.byteLength), n2), this.#s(0, n2, t2.length);
    } finally {
      this.module._free(n2);
    }
  }
  #s(e3, t2, n2) {
    let r2 = this.module._needle_embed(e3, t2, n2, 0, 0);
    if (r2 <= 0) throw this.#a(`needle_embed`);
    if (r2 > 1048576) throw new l(`INVALID_RESPONSE`, `Unexpected embedding dimension: ${r2}.`);
    let i2 = this.#r(r2 * 4);
    try {
      if (this.module._needle_embed(e3, t2, n2, i2, r2) !== r2) throw this.#a(`needle_embed`);
      let a2 = new Float32Array(this.module.HEAPU8.buffer, i2, r2).slice();
      if (!a2.every(Number.isFinite)) throw new l(`INVALID_RESPONSE`, `Engine returned a non-finite embedding.`);
      return a2;
    } finally {
      this.module._free(i2);
    }
  }
  reset() {
    this.module._needle_reset();
  }
};
var ne = `Cactus-Compute/needle3`;
var S = `2ae11323dc000f5e70c49f7403efa6af12ba9e67`;
var C = { "needle.cjs": { path: `wasm/needle.js`, size: 63072, sha256: `964681b2a5ec3c4db2f06e45a5b60c8981a7d4ab4cac16ef6bf5b1988657a5f1` }, "needle.wasm": { path: `wasm/needle.wasm`, size: 923348, sha256: `c43f48e11f302087250d1e406024956781cd2f02595a5e343b3d7ddd5ef707fa` }, LICENSE: { path: `LICENSE`, size: 11358, sha256: `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30` } };
var w = { repository: `Cactus-Compute/whistle`, revision: `b358ddadd89b7a713b5aa131f23032d3cca1b251`, path: `whistle.cact`, size: 16919407, sha256: `b6e02f048568ac5d01a2042556c658061e699acbc0aa2a1439f52f3d461dffeb` };
var T = { path: `needle3.cact`, size: 35335380, sha256: `c9d915eca282ed42d1a09b143b592adb4cc6744ffe2d294adf5cfc5548170c38` };
var E = Object.freeze({ name: `needle3`, revision: S, size: T.size, sha256: T.sha256, url: `https://huggingface.co/${ne}/resolve/${S}/${T.path}` });
T.path, Object.freeze({ name: `whistle`, revision: w.revision, size: w.size, sha256: w.sha256, url: `https://huggingface.co/${w.repository}/resolve/${w.revision}/${w.path}` }), w.path;
var D = Object.freeze(C[`needle.wasm`]);
var re = `cactus-needle-${E.revision}`;
async function O(e3, t2, n2, r2) {
  if (n2 !== void 0 && e3.length !== n2) throw new l(`INTEGRITY_ERROR`, `Asset size does not match the pinned artifact.`);
  if (t2) {
    if (!globalThis.crypto?.subtle) throw new l(`UNSUPPORTED_ENVIRONMENT`, `Model integrity verification requires HTTPS or localhost.`);
    let n3 = new Uint8Array(await crypto.subtle.digest(`SHA-256`, e3));
    if (Array.from(n3, (e4) => e4.toString(16).padStart(2, `0`)).join(``) !== t2) throw new l(`INTEGRITY_ERROR`, `Asset failed SHA-256 verification.`);
  }
  r2 && v(e3);
}
async function k(e3, t2, n2) {
  if (!e3.ok || !e3.body) throw new l(`DOWNLOAD_FAILED`, `Asset download failed: HTTP ${e3.status}.`);
  let r2 = Number(e3.headers.get(`content-length`)), i2 = t2 ?? (r2 > 0 ? r2 : void 0), a2 = e3.body.getReader(), o2 = [], s2 = 0;
  try {
    for (; ; ) {
      let { done: e4, value: r3 } = await a2.read();
      if (e4) break;
      if (s2 += r3.byteLength, t2 !== void 0 && s2 > t2) throw new l(`INTEGRITY_ERROR`, `Asset exceeds its pinned size.`);
      o2.push(r3), n2?.({ loaded: s2, ...i2 === void 0 ? {} : { total: i2, percentage: Math.min(100, s2 / i2 * 100) } });
    }
  } catch (e4) {
    throw await a2.cancel().catch(() => {
    }), e4;
  } finally {
    a2.releaseLock();
  }
  let c2 = new Uint8Array(s2), u2 = 0;
  for (let e4 of o2) c2.set(e4, u2), u2 += e4.length;
  return c2;
}
async function A(e3, t2, n2, r2) {
  let i2 = n2 ? t2.modelSha256 : D.sha256, a2 = n2 ? t2.modelSize : D.size, o2 = new URL(e3);
  i2 && o2.searchParams.set(`__needle_sha256`, i2);
  let s2;
  if (t2.cache) try {
    s2 = await globalThis.caches?.open(re);
  } catch {
  }
  let c2;
  try {
    c2 = await s2?.match(o2.href);
  } catch {
  }
  if (c2) {
    let e4 = new Uint8Array(await c2.arrayBuffer());
    try {
      await O(e4, i2, a2, n2);
    } catch (e5) {
      throw await s2?.delete(o2.href).catch(() => {
      }), e5;
    }
    return r2?.({ loaded: e4.length, total: e4.length, percentage: 100 }), e4;
  }
  if (t2.offline) throw new l(`MODEL_NOT_FOUND`, `Offline asset is not cached: ${e3}. Load it once online with cache enabled.`);
  let d2;
  try {
    d2 = await k(await fetch(e3, { credentials: `same-origin` }), a2, r2);
  } catch (e4) {
    throw e4 instanceof l ? e4 : new l(`DOWNLOAD_FAILED`, `Cannot load ${n2 ? `model` : `WASM`}: ${u(e4)}`, { cause: e4 });
  }
  await O(d2, i2, a2, n2);
  try {
    await s2?.put(o2.href, new Response(d2, { headers: { "content-type": `application/octet-stream` } }));
  } catch {
  }
  return r2?.({ loaded: d2.length, total: d2.length, percentage: 100 }), d2;
}
async function j(e3, t2) {
  let n2 = typeof e3.model == `string` ? await A(e3.model, e3, true, t2) : e3.model;
  return typeof e3.model != `string` && (await O(n2, e3.modelSha256, e3.modelSize, true), t2({ loaded: n2.length, total: n2.length, percentage: 100 })), { model: n2, wasmBinary: await A(e3.wasmUrl, e3, false) };
}
var M = globalThis;
var N;
var P = false;
function F(e3, t2) {
  M.postMessage({ type: `error`, ...t2 === void 0 ? {} : { id: t2 }, code: e3 instanceof l ? e3.code : `ENGINE_ERROR`, message: u(e3) });
}
M.onmessage = async ({ data: e3 }) => {
  if (`type` in e3 && e3.type === `init`) {
    if (P) {
      F(new l(`INVALID_ARGUMENT`, `Worker already initialized.`));
      return;
    }
    P = true;
    try {
      let { model: t2, wasmBinary: n2 } = await j(e3.config, (e4) => M.postMessage({ type: `progress`, progress: e4 }));
      globalThis.fetch = async () => {
        throw new l(`ENGINE_ERROR`, `Network access is disabled during inference.`);
      }, N = te.create(await (0, c.default)({ wasmBinary: n2 }), e3.config, t2), M.postMessage({ type: `ready` });
    } catch (e4) {
      F(e4), M.close();
    }
  } else if (!(`type` in e3)) try {
    if (!N) throw new l(`ENGINE_ERROR`, `Worker is not ready.`);
    let t2;
    switch (e3.method) {
      case `transcribe`:
        t2 = N.transcribe(e3.audio, e3.settings);
        break;
      case `embedAudio`:
        t2 = N.embedAudio(e3.audio);
        break;
      case `streamTranscribe`:
        t2 = N.streamTranscribe(e3.audio, e3.settings);
        break;
      case `complete`:
        t2 = N.complete(e3.input, e3.maxNewTokens, e3.toolsJson);
        break;
      case `embed`:
        t2 = N.embed(e3.input);
        break;
      case `reset`:
        N.reset();
        break;
      default:
        throw new l(`INVALID_ARGUMENT`, `Unknown worker operation.`);
    }
    M.postMessage({ type: `result`, id: e3.id, value: t2 }, t2 instanceof Float32Array ? [t2.buffer] : []);
  } catch (t2) {
    F(t2, e3.id), t2 instanceof WebAssembly.RuntimeError && (F(t2), M.close());
  }
};
