/** Tasks and the planning. */
export const fr = {
    tasks: {
        status: {
            A_FAIRE: 'À faire',
            EN_COURS: 'En cours',
            TERMINE: 'Terminé',
        },
        priority: {
            label: 'Priorité',
            choose: 'Choisir la priorité',
            BASSE: 'Basse',
            NORMALE: 'Normale',
            HAUTE: 'Haute',
            URGENTE: 'Urgente',
        },
        assignee: {
            choose: 'Choisir les responsables',
            nobody: 'Personne',
            count_one: '{{count}} responsable',
            count_other: '{{count}} responsables',
            done: 'OK',
        },
    },
    planning: {
        calendar: '📅 Calendrier',
        gantt: '📊 Gantt',
        previousMonth: 'Mois précédent',
        nextMonth: 'Mois suivant',
        today: "Aujourd'hui",
        ganttEmpty: 'Aucune tâche sur cette période.',
        calendarEmpty: "Aucune tâche à planifier pour l'instant.",
    },
}

/** The same, in English. */
export const en: typeof fr = {
    tasks: {
        status: {
            A_FAIRE: 'To do',
            EN_COURS: 'In progress',
            TERMINE: 'Done',
        },
        priority: {
            label: 'Priority',
            choose: 'Choose the priority',
            BASSE: 'Low',
            NORMALE: 'Normal',
            HAUTE: 'High',
            URGENTE: 'Urgent',
        },
        assignee: {
            choose: 'Choose who is in charge',
            nobody: 'Nobody',
            count_one: '{{count}} person in charge',
            count_other: '{{count}} people in charge',
            done: 'Done',
        },
    },
    planning: {
        calendar: '📅 Calendar',
        gantt: '📊 Gantt',
        previousMonth: 'Previous month',
        nextMonth: 'Next month',
        today: 'Today',
        ganttEmpty: 'No task in this period.',
        calendarEmpty: 'No task to plan yet.',
    },
}
