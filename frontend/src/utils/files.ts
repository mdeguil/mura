import { currentLanguage } from '../i18n'

/** The heaviest file a note takes, as the server says too. */
export const MAX_FILE_BYTES = 10 * 1024 * 1024

/** The kinds of file a note takes, by extension, as the server checks them. */
export const ALLOWED_EXTENSIONS = [
    'png', 'jpg', 'jpeg', 'gif', 'webp',
    'pdf',
    'docx', 'xlsx', 'pptx',
    'odt', 'ods', 'odp',
    'txt', 'csv',
    'zip',
] as const

/** For the file picker's `accept`, so that it offers the right files first. */
export const ACCEPT = ALLOWED_EXTENSIONS.map((ext) => `.${ext}`).join(',')

/**
 * A file's extension, in lower case.
 *
 * @param name the file's name
 * @returns what follows its last dot, or an empty string
 */
export function extensionOf(name: string): string {
    const dot = name.lastIndexOf('.')
    return dot < 0 ? '' : name.slice(dot + 1).toLowerCase()
}

/**
 * Why a file would be refused, checked before sending it so the person
 * does not wait for an upload that cannot succeed. The server checks again.
 *
 * @param file the file picked
 * @returns `tooLarge` or `badType`, or null when it can go
 */
export function fileProblem(file: { name: string; size: number }): 'tooLarge' | 'badType' | null {
    if (!(ALLOWED_EXTENSIONS as readonly string[]).includes(extensionOf(file.name))) return 'badType'
    if (file.size > MAX_FILE_BYTES) return 'tooLarge'
    return null
}

/**
 * A size people read, in the language on screen: "1,5 Mo", "1.5 MB".
 *
 * @param bytes the size
 * @returns it in o/Ko/Mo (French) or B/KB/MB (English)
 */
export function formatBytes(bytes: number): string {
    const english = currentLanguage() === 'en'
    const units = english ? ['B', 'KB', 'MB', 'GB'] : ['o', 'Ko', 'Mo', 'Go']
    let value = bytes
    let unit = 0
    while (value >= 1024 && unit < units.length - 1) {
        value /= 1024
        unit++
    }
    const digits = unit === 0 || value >= 10 ? 0 : 1
    const number = new Intl.NumberFormat(english ? 'en-GB' : 'fr-FR', { maximumFractionDigits: digits }).format(value)
    return `${number} ${units[unit]}`
}

/**
 * An emoji for a file's kind, for the list of a note's files.
 *
 * @param name the file's name
 * @returns the emoji
 */
export function fileIcon(name: string): string {
    switch (extensionOf(name)) {
        case 'pdf':
            return '📕'
        case 'docx':
        case 'odt':
        case 'txt':
            return '📝'
        case 'xlsx':
        case 'ods':
        case 'csv':
            return '📊'
        case 'pptx':
        case 'odp':
            return '📽️'
        case 'zip':
            return '🗜️'
        default:
            return '🖼️'
    }
}
