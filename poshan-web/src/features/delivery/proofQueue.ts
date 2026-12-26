import { ApiError } from '@/services/api/client'

/** What happened at one door. It stays on the phone until the server has it. */
export type AtTheDoor = {
  /** Whose proof it is: several people may use one phone. */
  owner: string
  organisationId: string
  runId: string
  stopId: string
  kind: 'delivery' | 'failure'
  fields: Record<string, string>
  photo: { type: string; data: ArrayBuffer } | null
  at: string
  /** Why the server did not accept it. It is not sent again until the driver has corrected it. */
  refused?: string
}

const DATABASE = 'poshan-delivery'
const PROOFS = 'proofs'

function open(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DATABASE, 1)
    request.onupgradeneeded = () => request.result.createObjectStore(PROOFS, { keyPath: ['owner', 'stopId'] })
    request.onsuccess = () => resolve(request.result)
    request.onerror = () => reject(request.error ?? new Error('The storage of this phone cannot be used.'))
  })
}

async function change(work: (proofs: IDBObjectStore) => void): Promise<void> {
  const database = await open()
  try {
    await new Promise<void>((resolve, reject) => {
      const transaction = database.transaction(PROOFS, 'readwrite')
      work(transaction.objectStore(PROOFS))
      transaction.oncomplete = () => resolve()
      transaction.onabort = () => reject(transaction.error ?? new Error('The proof could not be saved.'))
    })
  } finally {
    database.close()
  }
}

export const store = (proof: AtTheDoor) => change((proofs) => proofs.put(proof))
export const forget = (owner: string, stopId: string) => change((proofs) => proofs.delete([owner, stopId]))

/** The proofs of a person that the server does not have yet, in the order in which things happened. */
export async function waiting(owner: string): Promise<AtTheDoor[]> {
  const database = await open()
  try {
    const all = await new Promise<AtTheDoor[]>((resolve, reject) => {
      const request = database.transaction(PROOFS).objectStore(PROOFS).getAll()
      request.onsuccess = () => resolve(request.result)
      request.onerror = () => reject(request.error ?? new Error('The storage of this phone cannot be used.'))
    })
    return all.filter((proof) => proof.owner === owner).sort((one, other) => one.at.localeCompare(other.at))
  } finally {
    database.close()
  }
}

const TRY_AGAIN = new Set([401, 403, 408, 429])
/** The server has decided. Anything else, such as a lost connection or an ended session, may work later. */
export const isRefusal = (error: unknown): error is ApiError =>
  error instanceof ApiError && error.status >= 400 && error.status < 500 && !TRY_AGAIN.has(error.status)

export async function sendAll(owner: string, send: (proof: AtTheDoor) => Promise<unknown>): Promise<void> {
  for (const proof of await waiting(owner)) {
    if (proof.refused !== undefined) {
      continue
    }
    try {
      await send(proof)
      await forget(owner, proof.stopId)
    } catch (error) {
      if (!isRefusal(error)) {
        return
      }
      await store({ ...proof, refused: error.message })
    }
  }
}
