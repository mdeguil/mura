import { beforeEach, describe, expect, it, vi } from 'vitest'
import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import api from '../services/api'
import NotesPanel from './NotesPanel'
import { user } from '../test/fixtures'
import type { Note, NoteAttachment } from '../types'

vi.mock('../services/api')

const alice = user('alice')

function attachment(name: string, extra: Partial<NoteAttachment> = {}): NoteAttachment {
    return {
        id: `file-${name}`,
        name,
        contentType: 'application/pdf',
        sizeBytes: 1536,
        image: false,
        createdAt: '2026-12-01T10:00:00Z',
        ...extra,
    }
}

function note(title: string, extra: Partial<Note> = {}): Note {
    return {
        id: `note-${title}`,
        title,
        content: null,
        author: alice,
        attachments: [],
        createdAt: '2026-12-01T10:00:00Z',
        updatedAt: '2026-12-01T10:00:00Z',
        ...extra,
    }
}

describe('NotesPanel', () => {
    beforeEach(() => {
        vi.mocked(api.get).mockReset()
        vi.mocked(api.post).mockReset()
        vi.mocked(api.put).mockReset()
        vi.mocked(api.delete).mockReset()
        URL.createObjectURL = vi.fn(() => 'blob:preview')
        URL.revokeObjectURL = vi.fn()
    })

    it('lists the notes with their author and how many files they hold', async () => {
        vi.mocked(api.get).mockResolvedValueOnce({
            data: [note('Compte rendu', { content: 'Décisions du jour', attachments: [attachment('plan.pdf')] })],
        })

        render(<NotesPanel projectId="p1" />)

        const card = await screen.findByRole('button', { name: /Compte rendu/ })
        expect(card).toHaveTextContent('Décisions du jour')
        expect(card).toHaveTextContent('alice')
        expect(card).toHaveTextContent('1 fichier')
        expect(api.get).toHaveBeenCalledWith('/projects/p1/notes')
    })

    it('says so when there is no note yet', async () => {
        vi.mocked(api.get).mockResolvedValueOnce({ data: [] })

        render(<NotesPanel projectId="p1" />)

        expect(await screen.findByText(/Aucune note pour l’instant/)).toBeInTheDocument()
    })

    it('creates a note, then sends the files picked before it existed', async () => {
        const u = userEvent.setup()
        vi.mocked(api.get).mockResolvedValueOnce({ data: [] })
        const created = note('Idées')
        vi.mocked(api.post)
            .mockResolvedValueOnce({ data: created })
            .mockResolvedValueOnce({ data: { ...created, attachments: [attachment('devis.pdf')] } })

        render(<NotesPanel projectId="p1" />)
        await u.click(await screen.findByRole('button', { name: '+ Nouvelle note' }))
        const dialog = screen.getByRole('dialog')
        await u.type(within(dialog).getByRole('textbox', { name: 'Titre' }), 'Idées')
        await u.upload(within(dialog).getByLabelText('Ajouter des fichiers'), new File(['%PDF'], 'devis.pdf'))
        expect(within(dialog).getByText('En attente')).toBeInTheDocument()

        await u.click(within(dialog).getByRole('button', { name: 'Créer la note' }))

        await waitFor(() => expect(api.post).toHaveBeenCalledTimes(2))
        expect(api.post).toHaveBeenNthCalledWith(1, '/projects/p1/notes', { title: 'Idées', content: null })
        const [url, form] = vi.mocked(api.post).mock.calls[1]
        expect(url).toBe('/projects/p1/notes/note-Idées/attachments')
        expect((form as FormData).get('file')).toBeInstanceOf(File)
        expect(await within(dialog).findByRole('button', { name: 'devis.pdf' })).toBeInTheDocument()
        expect(screen.getByRole('button', { name: /Idées/, hidden: true })).toBeInTheDocument()
    })

    it('refuses a kind of file the server would refuse, without sending it', async () => {
        const u = userEvent.setup({ applyAccept: false })
        vi.mocked(api.get).mockResolvedValueOnce({ data: [note('Idées')] })

        render(<NotesPanel projectId="p1" />)
        await u.click(await screen.findByRole('button', { name: /Idées/ }))
        await u.upload(screen.getByLabelText('Ajouter des fichiers'), new File(['<svg/>'], 'logo.svg'))

        expect(screen.getByText(/« logo.svg » : ce type de fichier n’est pas accepté/)).toBeInTheDocument()
        expect(api.post).not.toHaveBeenCalled()
    })

    it('sends a file at once on a note that exists, and asks before deleting one', async () => {
        const u = userEvent.setup()
        const existing = note('Idées', { attachments: [attachment('photo.png', { contentType: 'image/png', image: true })] })
        vi.mocked(api.get).mockImplementation((url: string) =>
            Promise.resolve(url.endsWith('/notes') ? { data: [existing] } : { data: new Blob(['png']) })
        )
        vi.mocked(api.post).mockResolvedValueOnce({
            data: { ...existing, attachments: [...existing.attachments, attachment('devis.pdf')] },
        })
        vi.mocked(api.delete).mockResolvedValueOnce({ data: { ...existing, attachments: [attachment('devis.pdf')] } })

        render(<NotesPanel projectId="p1" />)
        await u.click(await screen.findByRole('button', { name: /Idées/ }))
        expect(await screen.findByRole('img', { name: 'Aperçu de photo.png' })).toHaveAttribute('src', 'blob:preview')

        await u.upload(screen.getByLabelText('Ajouter des fichiers'), new File(['%PDF'], 'devis.pdf'))
        expect(await screen.findByRole('button', { name: 'devis.pdf' })).toBeInTheDocument()
        expect(api.post).toHaveBeenCalledWith('/projects/p1/notes/note-Idées/attachments', expect.any(FormData), expect.anything())

        await u.click(screen.getByRole('button', { name: 'Retirer photo.png' }))
        await u.click(screen.getByRole('button', { name: 'Supprimer' }))

        expect(api.delete).toHaveBeenCalledWith('/projects/p1/notes/note-Idées/attachments/file-photo.png')
        await waitFor(() => expect(screen.queryByRole('img', { name: 'Aperçu de photo.png' })).not.toBeInTheDocument())
    })

    it('deletes a note after asking', async () => {
        const u = userEvent.setup()
        vi.mocked(api.get).mockResolvedValueOnce({ data: [note('Idées')] })
        vi.mocked(api.delete).mockResolvedValueOnce({})

        render(<NotesPanel projectId="p1" />)
        await u.click(await screen.findByRole('button', { name: /Idées/ }))
        await u.click(screen.getByRole('button', { name: 'Supprimer la note' }))
        await u.click(screen.getByRole('button', { name: 'Supprimer' }))

        expect(api.delete).toHaveBeenCalledWith('/projects/p1/notes/note-Idées')
        await waitFor(() => expect(screen.queryByRole('button', { name: /Idées/ })).not.toBeInTheDocument())
        expect(screen.getByText(/Aucune note pour l’instant/)).toBeInTheDocument()
    })
})
