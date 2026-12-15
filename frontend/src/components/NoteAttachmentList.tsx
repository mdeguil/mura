import { useTranslation } from 'react-i18next'
import { useEffect, useState } from 'react'
import api from '../services/api'
import type { NoteAttachment } from '../types'
import { fileIcon, formatBytes } from '../utils/files'

/** A file being sent, or waiting to be once the note exists. */
export interface PendingFile {
    key: string
    file: File
    /** 0 to 100 while it is sent; undefined while it waits. */
    progress?: number
}

/**
 * A picture attached to a note, fetched with the session token and shown
 * from a `blob:` address: an `<img src>` pointing at the API could not
 * carry the token, and the address is let go of when the thumbnail goes.
 */
function Thumbnail({ url, name }: { url: string; name: string }) {
    const { t } = useTranslation()
    const [src, setSrc] = useState<string | null>(null)
    const [failed, setFailed] = useState(false)

    useEffect(() => {
        let objectUrl: string | null = null
        let cancelled = false
        api.get<Blob>(url, { responseType: 'blob' })
            .then(({ data }) => {
                if (cancelled) return
                objectUrl = URL.createObjectURL(data)
                setSrc(objectUrl)
            })
            .catch(() => !cancelled && setFailed(true))
        return () => {
            cancelled = true
            if (objectUrl) URL.revokeObjectURL(objectUrl)
        }
    }, [url])

    if (failed || !src) {
        return (
            <span aria-hidden className="w-full h-full flex items-center justify-center text-2xl bg-surface-muted">
                {failed ? '🖼️' : ''}
            </span>
        )
    }
    return <img src={src} alt={t('notes.files.preview', { name })} className="w-full h-full object-cover" />
}

/**
 * A note's files: pictures as thumbnails, the rest as a list, then those
 * being sent or waiting to be. Each can be downloaded and removed.
 *
 * @param props the files, where they are served, and what to do with them
 */
export default function NoteAttachmentList({
    attachments,
    pending,
    baseUrl,
    onDownload,
    onRemove,
    onRemovePending,
}: {
    /** The files already on the note. */
    attachments: NoteAttachment[]
    /** Those being sent or queued. */
    pending: PendingFile[]
    /** The address of the note's files, an attachment's id appended to it. */
    baseUrl: string
    onDownload: (attachment: NoteAttachment) => void
    onRemove: (attachment: NoteAttachment) => void
    /** Drops a queued file before it is sent. */
    onRemovePending: (key: string) => void
}) {
    const { t } = useTranslation()
    const images = attachments.filter((a) => a.image)
    const documents = attachments.filter((a) => !a.image)

    if (attachments.length === 0 && pending.length === 0) return null

    return (
        <div className="flex flex-col gap-3">
            {images.length > 0 && (
                <ul className="grid grid-cols-3 sm:grid-cols-4 gap-2">
                    {images.map((image) => (
                        <li key={image.id} className="relative group aspect-square rounded-lg overflow-hidden border border-border">
                            <button
                                type="button"
                                onClick={() => onDownload(image)}
                                title={t('notes.files.download', { name: image.name })}
                                className="w-full h-full"
                            >
                                <Thumbnail url={`${baseUrl}/${image.id}`} name={image.name} />
                            </button>
                            <button
                                type="button"
                                onClick={() => onRemove(image)}
                                aria-label={t('notes.files.remove', { name: image.name })}
                                className="absolute top-1 right-1 w-8 h-8 rounded-full bg-black/60 text-white text-sm flex items-center justify-center hover:bg-black/80 transition"
                            >
                                ✕
                            </button>
                        </li>
                    ))}
                </ul>
            )}

            {(documents.length > 0 || pending.length > 0) && (
                <ul className="flex flex-col divide-y divide-border border border-border rounded-lg">
                    {documents.map((doc) => (
                        <li key={doc.id} className="flex items-center gap-2 px-3 py-2 text-sm">
                            <span aria-hidden>{fileIcon(doc.name)}</span>
                            <button
                                type="button"
                                onClick={() => onDownload(doc)}
                                title={t('notes.files.download', { name: doc.name })}
                                className="flex-1 min-w-0 text-left truncate text-slate-700 hover:text-brand-600 hover:underline"
                            >
                                {doc.name}
                            </button>
                            <span className="shrink-0 text-xs text-slate-400">{formatBytes(doc.sizeBytes)}</span>
                            <button
                                type="button"
                                onClick={() => onRemove(doc)}
                                aria-label={t('notes.files.remove', { name: doc.name })}
                                className="shrink-0 w-8 h-8 rounded-lg text-slate-400 hover:text-red-500 hover:bg-red-50 transition"
                            >
                                ✕
                            </button>
                        </li>
                    ))}
                    {pending.map((item) => (
                        <li key={item.key} className="flex items-center gap-2 px-3 py-2 text-sm text-slate-500">
                            <span aria-hidden>{fileIcon(item.file.name)}</span>
                            <span className="flex-1 min-w-0 truncate">{item.file.name}</span>
                            {item.progress === undefined ? (
                                <>
                                    <span className="shrink-0 text-xs">{t('notes.files.queued')}</span>
                                    <button
                                        type="button"
                                        onClick={() => onRemovePending(item.key)}
                                        aria-label={t('notes.files.remove', { name: item.file.name })}
                                        className="shrink-0 w-8 h-8 rounded-lg text-slate-400 hover:text-red-500 hover:bg-red-50 transition"
                                    >
                                        ✕
                                    </button>
                                </>
                            ) : (
                                <span className="shrink-0 flex items-center gap-2 text-xs" role="status">
                                    <span className="w-16 h-1.5 rounded-full bg-surface-muted overflow-hidden">
                                        <span className="block h-full bg-brand-500" style={{ width: `${item.progress}%` }} />
                                    </span>
                                    {t('notes.files.uploading', { percent: item.progress })}
                                </span>
                            )}
                        </li>
                    ))}
                </ul>
            )}
        </div>
    )
}
