import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import jsQR from 'jsqr'
import { afterEach, expect, it, vi } from 'vitest'
import { qrModules } from './qr'
import { ScanField } from './ScanField'

afterEach(() => vi.unstubAllGlobals())

function withCamera(getUserMedia: () => Promise<unknown>) {
  vi.stubGlobal('navigator', Object.create(navigator, { mediaDevices: { value: { getUserMedia } } }))
}

it('offers the camera only where there is one', () => {
  render(<ScanField label="Box" onScan={() => {}} />)
  expect(screen.queryByRole('button', { name: 'Use the camera' })).not.toBeInTheDocument()
})

it('says so when the camera may not be used, and typing still works', async () => {
  withCamera(() => Promise.reject(new DOMException('no', 'NotAllowedError')))
  const codes: string[] = []
  render(<ScanField label="Box" onScan={(code) => codes.push(code)} />)
  await userEvent.click(screen.getByRole('button', { name: 'Use the camera' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('The camera cannot be used. Type the code instead.')
  await userEvent.type(screen.getByLabelText('Box'), 'ab23{Enter}')
  expect(codes).toEqual(['AB23'])
})

it('turns the camera off when it is closed', async () => {
  const stop = vi.fn()
  withCamera(() => Promise.resolve({ getTracks: () => [{ stop }] }))
  vi.spyOn(HTMLMediaElement.prototype, 'play').mockResolvedValue()
  render(<ScanField label="Box" onScan={() => {}} />)
  await userEvent.click(screen.getByRole('button', { name: 'Use the camera' }))
  await userEvent.click(await screen.findByRole('button', { name: 'Close the camera' }))
  expect(stop).toHaveBeenCalled()
})

it('prints codes that the camera can read back', () => {
  const modules = qrModules('BOXAAA22')
  const scale = 4
  const quiet = 4
  const size = (modules.length + quiet * 2) * scale
  const pixels = new Uint8ClampedArray(size * size * 4).fill(255)
  modules.forEach((row, y) =>
    row.forEach((isDark, x) => {
      for (let i = 0; isDark && i < scale * scale; i += 1) {
        const px = (x + quiet) * scale + (i % scale)
        const py = (y + quiet) * scale + Math.floor(i / scale)
        pixels.fill(0, (py * size + px) * 4, (py * size + px) * 4 + 3)
      }
    }),
  )
  expect(jsQR(pixels, size, size)?.data).toBe('BOXAAA22')
})
