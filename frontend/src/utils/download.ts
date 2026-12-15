/**
 * Hands a file the server sent to the browser, which saves it. Downloads
 * go through the API client rather than a plain link because the API wants
 * the session token in a header, which a link cannot carry.
 *
 * @param blob the file
 * @param fileName the name to save it under
 */
export function saveBlob(blob: Blob, fileName: string) {
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = fileName
    link.click()
    URL.revokeObjectURL(url)
}

/**
 * The file name a `Content-Disposition` header gives, the UTF-8 form
 * (`filename*=UTF-8''…`) first, since the plain one may have lost its accents.
 *
 * @param header the header's value, if the response had one
 * @param fallback the name to use when the header names none
 * @returns the name to save the file under
 */
export function fileNameFrom(header: string | undefined, fallback: string): string {
    if (!header) return fallback

    const encoded = /filename\*=UTF-8''([^;]+)/i.exec(header)
    if (encoded) {
        try {
            return decodeURIComponent(encoded[1].trim())
        } catch {
            // A malformed name falls through to the plain one.
        }
    }

    const plain = /filename="?([^";]+)"?/i.exec(header)
    return plain ? plain[1].trim() : fallback
}
