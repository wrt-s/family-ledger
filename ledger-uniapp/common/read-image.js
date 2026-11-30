/**
 * 把本地选中的图片读成 base64（可带 data: 前缀，后端会规范化）。
 * App 端沿用票据识别的兜底：Bitmap → plus.io.FileReader → getFileSystemManager，
 * 并兼容 file://、绝对路径、content:// 以及 compressImage 超时。
 */
function pathCandidates(path) {
  const list = []
  const add = (p) => { if (p && list.indexOf(p) < 0) list.push(p) }
  add(path)
  if (!path) return list
  if (path.indexOf('file://') === 0) {
    add(path.substring(7))
  } else if (path.indexOf('content://') !== 0 && path.charAt(0) === '/') {
    add('file://' + path)
  }
  try {
    if (typeof plus !== 'undefined' && plus.io && plus.io.convertLocalFileSystemURL) {
      const conv = plus.io.convertLocalFileSystemURL(path)
      add(conv)
      if (conv && conv.charAt(0) === '/') add('file://' + conv)
    }
  } catch (e) { /* 忽略路径转换失败，继续试其他候选 */ }
  return list
}

function tryReadAppImagePath(path, onOk, onFail) {
  const tryFs = () => {
    if (typeof uni.getFileSystemManager !== 'function') return onFail()
    try {
      uni.getFileSystemManager().readFile({
        filePath: path,
        encoding: 'base64',
        success: (r) => (r && r.data) ? onOk(r.data) : onFail(),
        fail: onFail
      })
    } catch (e) {
      onFail()
    }
  }
  const tryPlusIo = () => {
    if (typeof plus === 'undefined' || !plus.io || !plus.io.resolveLocalFileSystemURL) return tryFs()
    try {
      plus.io.resolveLocalFileSystemURL(path, (entry) => {
        entry.file((file) => {
          const reader = new plus.io.FileReader()
          reader.onloadend = (e) => {
            const res = e.target && e.target.result
            res ? onOk(res) : tryFs()
          }
          reader.onerror = tryFs
          reader.readAsDataURL(file)
        }, tryFs)
      }, tryFs)
    } catch (e) {
      tryFs()
    }
  }
  if (typeof plus !== 'undefined' && plus.nativeObj && plus.nativeObj.Bitmap) {
    try {
      const bitmap = new plus.nativeObj.Bitmap('fl-avatar-' + Date.now() + '-' + Math.random().toString(16).slice(2))
      bitmap.load(path, () => {
        try {
          const data = bitmap.toBase64()
          bitmap.clear()
          data ? onOk(data) : tryPlusIo()
        } catch (e) {
          try { bitmap.clear() } catch (e2) {}
          tryPlusIo()
        }
      }, () => {
        try { bitmap.clear() } catch (e) {}
        tryPlusIo()
      })
      return
    } catch (e) {
      tryPlusIo()
      return
    }
  }
  tryPlusIo()
}

function normalizeBase64(data) {
  if (!data) return ''
  return String(data)
}

export function readLocalImageAsBase64(path, fallbackPath) {
  return new Promise((resolve, reject) => {
    const fail = () => reject(new Error('图片读取失败，请重选'))
    const done = (data) => {
      const s = normalizeBase64(data)
      if (!s) return fail()
      resolve(s)
    }

    // #ifdef H5
    fetch(path).then(r => r.blob()).then(blob => {
      const reader = new FileReader()
      reader.onloadend = () => done(reader.result)
      reader.onerror = fail
      reader.readAsDataURL(blob)
    }).catch(fail)
    return
    // #endif

    // #ifdef MP-WEIXIN
    uni.getFileSystemManager().readFile({
      filePath: path,
      encoding: 'base64',
      success: (r) => done(r.data),
      fail
    })
    return
    // #endif

    // #ifdef APP-PLUS
    const tryFallback = () => {
      if (fallbackPath && fallbackPath !== path) {
        readLocalImageAsBase64(fallbackPath).then(resolve, reject)
      } else {
        fail()
      }
    }
    const candidates = pathCandidates(path)
    const tryAt = (i) => {
      if (i >= candidates.length) return tryFallback()
      tryReadAppImagePath(candidates[i], (data) => {
        const s = normalizeBase64(data)
        s ? done(s) : tryAt(i + 1)
      }, () => tryAt(i + 1))
    }
    tryAt(0)
    // #endif
  })
}

export function compressThenRead(path, quality = 70, timeoutMs = 3000) {
  return new Promise((resolve, reject) => {
    // #ifdef APP-PLUS || MP-WEIXIN
    let settled = false
    const go = (p, fallback) => {
      if (settled) return
      settled = true
      readLocalImageAsBase64(p, fallback).then(resolve, reject)
    }
    try {
      uni.compressImage({
        src: path,
        quality,
        success: (c) => go(c.tempFilePath || path, path),
        fail: () => go(path)
      })
    } catch (e) {
      go(path)
    }
    setTimeout(() => go(path), timeoutMs)
    return
    // #endif
    // #ifndef APP-PLUS || MP-WEIXIN
    readLocalImageAsBase64(path).then(resolve, reject)
    // #endif
  })
}