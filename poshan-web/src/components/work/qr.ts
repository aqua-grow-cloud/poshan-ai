import qrcode from 'qrcode-generator'

/** The dark (true) and light squares of a code, row by row. */
export function qrModules(value: string): boolean[][] {
  const code = qrcode(0, 'M')
  code.addData(value)
  code.make()
  const size = code.getModuleCount()
  return Array.from({ length: size }, (_, row) => Array.from({ length: size }, (_, column) => code.isDark(row, column)))
}
