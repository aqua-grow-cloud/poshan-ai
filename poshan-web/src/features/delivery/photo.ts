const LONGEST_SIDE = 1600
const QUALITY = 0.8

/**
 * A smaller copy of a photo, for a slow connection. It also leaves out what the camera wrote into the file, such as
 * the place. A phone that cannot do this sends the photo as it is.
 */
export async function smallPhoto(file: File): Promise<{ type: string; data: ArrayBuffer }> {
  const small = await shrink(file).catch(() => null)
  const photo = small ?? file
  return { type: photo.type, data: await photo.arrayBuffer() }
}

async function shrink(file: File): Promise<Blob | null> {
  const picture = await createImageBitmap(file, { imageOrientation: 'from-image' })
  try {
    const scale = Math.min(1, LONGEST_SIDE / Math.max(picture.width, picture.height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.round(picture.width * scale)
    canvas.height = Math.round(picture.height * scale)
    const context = canvas.getContext('2d')
    if (!context) {
      return null
    }
    context.drawImage(picture, 0, 0, canvas.width, canvas.height)
    return await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', QUALITY))
  } finally {
    picture.close()
  }
}
