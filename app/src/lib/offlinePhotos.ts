/** 待上传照片的 IndexedDB 队列：保存原始 File，刷新页面后仍可续传。 */
export interface QueuedPhoto {
  id: string
  bookId: string
  file: File
  createdAt: number
}

const DB_NAME = 'echobook-offline'
const STORE = 'photos'

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    if (typeof indexedDB === 'undefined') {
      reject(new Error('当前环境不支持离线照片'))
      return
    }
    const request = indexedDB.open(DB_NAME, 1)
    request.onupgradeneeded = () => {
      const db = request.result
      if (!db.objectStoreNames.contains(STORE)) {
        const store = db.createObjectStore(STORE, { keyPath: 'id' })
        store.createIndex('bookId', 'bookId', { unique: false })
      }
    }
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error ?? new Error('无法打开离线照片库'))
  })
}

export async function queuePhoto(
  bookId: string,
  file: File,
  id: string = crypto.randomUUID(),
): Promise<QueuedPhoto> {
  const item: QueuedPhoto = { id, bookId, file, createdAt: Date.now() }
  const db = await openDb()
  try {
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE, 'readwrite')
      tx.objectStore(STORE).put(item)
      tx.oncomplete = () => resolve()
      tx.onerror = () => reject(tx.error ?? new Error('照片暂存失败'))
      tx.onabort = () => reject(tx.error ?? new Error('照片暂存失败'))
    })
    return item
  } finally {
    db.close()
  }
}

export async function listQueuedPhotos(bookId: string): Promise<QueuedPhoto[]> {
  const db = await openDb()
  try {
    return await new Promise<QueuedPhoto[]>((resolve, reject) => {
      const tx = db.transaction(STORE, 'readonly')
      const request = tx.objectStore(STORE).index('bookId').getAll(bookId)
      request.onsuccess = () => {
        const rows = (request.result as QueuedPhoto[])
          .filter((row) => row && row.bookId === bookId && row.file instanceof Blob)
          .sort((a, b) => a.createdAt - b.createdAt)
        resolve(rows)
      }
      request.onerror = () => reject(request.error ?? new Error('读取离线照片失败'))
    })
  } finally {
    db.close()
  }
}

export async function removeQueuedPhoto(id: string): Promise<void> {
  const db = await openDb()
  try {
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE, 'readwrite')
      tx.objectStore(STORE).delete(id)
      tx.oncomplete = () => resolve()
      tx.onerror = () => reject(tx.error ?? new Error('清理离线照片失败'))
    })
  } finally {
    db.close()
  }
}
