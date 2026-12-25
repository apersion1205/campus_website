export interface CompressImageOptions {
  /** 最长边像素上限，默认 1280 */
  maxSide?: number
  /** JPEG 质量 0-1，默认 0.8 */
  quality?: number
  /** 超过该字节数的 GIF 直接拒绝（GIF 不压缩） */
  maxBytes?: number
}

function loadImage(file: File): Promise<ImageBitmap | HTMLImageElement> {
  if (typeof createImageBitmap === 'function') {
    return createImageBitmap(file).catch(() => loadByElement(file))
  }
  return loadByElement(file)
}

function loadByElement(file: File): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const url = URL.createObjectURL(file)
    const img = new Image()
    img.onload = () => {
      URL.revokeObjectURL(url)
      resolve(img)
    }
    img.onerror = () => {
      URL.revokeObjectURL(url)
      reject(new Error('图片读取失败'))
    }
    img.src = url
  })
}

/**
 * 浏览器端图片压缩：等比缩放到最长边不超过 maxSide 并转 JPEG，失败时回退原文件。
 * GIF 保持原样（避免丢失动画），超出大小限制时抛出错误。
 */
export async function compressImage(file: File, options: CompressImageOptions = {}): Promise<File> {
  const { maxSide = 1280, quality = 0.8, maxBytes = 5 * 1024 * 1024 } = options
  if (!file.type.startsWith('image/')) {
    throw new Error('只能上传图片文件')
  }
  if (file.type === 'image/gif') {
    if (file.size > maxBytes) {
      throw new Error('GIF 图片不能超过 5MB')
    }
    return file
  }
  const source = await loadImage(file)
  const scale = Math.min(1, maxSide / Math.max(source.width, source.height))
  const width = Math.max(1, Math.round(source.width * scale))
  const height = Math.max(1, Math.round(source.height * scale))
  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = height
  const ctx = canvas.getContext('2d')
  if (!ctx) {
    return file
  }
  // 透明 PNG 转 JPEG 时以白色为底
  ctx.fillStyle = '#ffffff'
  ctx.fillRect(0, 0, width, height)
  ctx.drawImage(source, 0, 0, width, height)
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', quality))
  if (!blob) {
    return file
  }
  if (scale === 1 && blob.size >= file.size && file.size <= maxBytes) {
    return file
  }
  const name = `${file.name.replace(/\.[^.]+$/, '') || 'image'}.jpg`
  return new File([blob], name, { type: 'image/jpeg' })
}
