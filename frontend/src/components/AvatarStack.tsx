import UserAvatar from './UserAvatar'
import type { User } from '../types'

/**
 * A few people as overlapping avatars, the rest counted: what a task card
 * has room for when several people are in charge.
 *
 * @param props the people and how many to draw
 */
export default function AvatarStack({
    users,
    max = 3,
}: {
    /** The people, in the order they are drawn. */
    users: User[]
    /** How many avatars to draw before counting the rest. */
    max?: number
}) {
    const shown = users.slice(0, max)
    const rest = users.length - shown.length

    return (
        <span className="flex items-center -space-x-1.5">
            {shown.map((user) => (
                <span key={user.id} className="rounded-full ring-2 ring-surface">
                    <UserAvatar user={user} size="sm" />
                </span>
            ))}
            {rest > 0 && (
                <span
                    className="w-6 h-6 rounded-full ring-2 ring-surface bg-surface-muted text-[10px] font-medium text-slate-500 flex items-center justify-center"
                    title={users.slice(max).map((u) => u.username).join(', ')}
                >
                    +{rest}
                </span>
            )}
        </span>
    )
}
