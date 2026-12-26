import jsQR from 'jsqr'
import { useEffect, useEffectEvent, useRef } from 'react'
import { workText } from './words'

const LOOK_EVERY_MS = 150
/** The same label stays in front of the camera for a while; it counts once. */
const SAME_CODE_AGAIN_MS = 3000
const WIDTH = 640

type CameraProps = { onCode: (code: string) => void; onRefused: () => void }

/** Looks for a code in the picture of the camera. Nothing is recorded or sent anywhere. */
export default function Camera({ onCode, onRefused }: CameraProps) {
  const video = useRef<HTMLVideoElement>(null)
  const found = useEffectEvent(onCode)
  const refused = useEffectEvent(onRefused)

  useEffect(() => {
    const canvas = document.createElement('canvas')
    let stream: MediaStream | undefined
    let isOver = false
    let last = { code: '', at: 0 }

    function look() {
      const picture = video.current
      if (!picture || picture.readyState < HTMLMediaElement.HAVE_CURRENT_DATA || picture.videoWidth === 0) {
        return
      }
      canvas.width = WIDTH
      canvas.height = Math.round((WIDTH * picture.videoHeight) / picture.videoWidth)
      const context = canvas.getContext('2d', { willReadFrequently: true })
      if (!context) {
        return
      }
      context.drawImage(picture, 0, 0, canvas.width, canvas.height)
      const { data } = context.getImageData(0, 0, canvas.width, canvas.height)
      const code = jsQR(data, canvas.width, canvas.height, { inversionAttempts: 'dontInvert' })?.data
      if (code && (code !== last.code || Date.now() - last.at > SAME_CODE_AGAIN_MS)) {
        found(code)
      }
      if (code) {
        last = { code, at: Date.now() }
      }
    }

    navigator.mediaDevices
      .getUserMedia({ video: { facingMode: 'environment' } })
      .then(async (opened) => {
        stream = opened
        if (isOver) {
          stopAll(opened)
        } else if (video.current) {
          video.current.srcObject = opened
          await video.current.play()
        }
      })
      .catch(() => {
        if (!isOver) {
          refused()
        }
      })
    const timer = setInterval(look, LOOK_EVERY_MS)
    return () => {
      isOver = true
      clearInterval(timer)
      stopAll(stream)
    }
  }, [])

  return (
    <video
      ref={video}
      muted
      playsInline
      aria-label={workText.cameraPicture}
      className="aspect-video w-full max-w-md rounded-xl border border-border bg-black object-cover"
    />
  )
}

const stopAll = (stream: MediaStream | undefined) => stream?.getTracks().forEach((track) => track.stop())
