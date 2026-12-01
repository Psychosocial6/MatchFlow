const tournamentStatuses = {
    DRAFT: "Черновик", REGISTRATION: "Регистрация", ONGOING: "Идёт", FINISHED: "Завершён", CANCELLED: "Отменён"
};
const formats = {
    SINGLE_ELIMINATION: "На выбывание", DOUBLE_ELIMINATION: "Двойное выбывание",
    ROUND_ROBIN: "Круговой", SWISS: "Швейцарская система"
};
const applicantStatuses = { PENDING: "На рассмотрении", APPROVED: "Принята", REJECTED: "Отклонена" };
function watchMatches(id, onChange) {
    let closed = false;
    let retry;
    let socket;

    function connect() {
        const address = new URL("/match-updates", location.href);
        address.protocol = address.protocol === "https:" ? "wss:" : "ws:";
        socket = new WebSocket(address, "v12.stomp");
        socket.onopen = () => socket.send("CONNECT\naccept-version:1.2\nhost:" + address.hostname + "\n\n\0");
        socket.onmessage = event => {
            for (const raw of String(event.data).split("\0")) {
                const frame = raw.trimStart();
                if (frame.startsWith("CONNECTED\n")) {
                    socket.send("SUBSCRIBE\nid:matches\ndestination:/topic/tournaments/" + id + "\nack:auto\n\n\0");
                    onChange();
                } else if (frame.startsWith("MESSAGE\n")) {
                    onChange();
                }
            }
        };
        socket.onclose = () => { if (!closed) retry = setTimeout(connect, 2000); };
    }

    connect();
    return () => {
        closed = true;
        clearTimeout(retry);
        socket?.close();
    };
}
const stages = { SINGLE: "Основная сетка", UPPER: "Верхняя сетка", LOWER: "Нижняя сетка", FINAL: "Финал",
    RESET: "Повторный финал", ROUND_ROBIN: "Круговой этап", SWISS: "Швейцарский этап" };

function SelectField({ label, options, ...props }) {
    return h("label", null, label, h("select", { required: true, ...props },
        options.map(([value, name]) => h("option", { value, key: value }, name))));
}

function ResetPassword({ resetToken, onComplete } = {}) {
    const [notice, setNotice] = useState(null);
    const [busy, setBusy] = useState(false);
    async function submit(event) {
        event.preventDefault();
        const data = new FormData(event.currentTarget);
        setBusy(true);
        try {
            await api("/api/auth/password-reset/" + (resetToken ? "confirm" : "request"), {
                body: resetToken ? { token: resetToken, password: data.get("password") } : { email: data.get("email") }
            });
            if (resetToken) onComplete();
            else setNotice({ message: "Если этот адрес подтверждён, на него придёт ссылка для сброса пароля." });
        } catch (error) {
            setNotice({ kind: "error", message: error.message });
        } finally {
            setBusy(false);
        }
    }
    return h("form", { className: "stack across", onSubmit: submit },
        resetToken ? h(Field, { label: "Новый пароль", name: "password", type: "password", minLength: 8,
            maxLength: 72, autoComplete: "new-password" })
            : h(Field, { label: "Email", name: "email", type: "email", autoComplete: "email" }),
        h("button", { className: "action", disabled: busy }, resetToken ? "Сохранить пароль" : "Отправить ссылку"),
        h(Note, { notice }));
}

function ProfileActivity({ account, onUpdated }) {
    const [activity, setActivity] = useState(null);
    const [notice, setNotice] = useState(null);
    const [reload, setReload] = useState(0);
    useEffect(() => {
        let active = true;
        api("/api/auth/me/activity").then(result => { if (active) setActivity(result); })
            .catch(error => { if (active) setNotice({ kind: "error", message: error.message }); });
        return () => { active = false; };
    }, [reload]);

    async function submit(event, path, method, body, message) {
        event.preventDefault();
        try {
            const result = await api(path, { method, body });
            if (path === "/api/auth/me") onUpdated(result);
            else { event.target.reset(); setReload(value => value + 1); }
            setNotice({ kind: "success", message });
        } catch (error) {
            setNotice({ kind: "error", message: error.message });
        }
    }

    return h(Fragment, null,
        h("form", { className: "stack", onSubmit: event => {
            const data = new FormData(event.currentTarget);
            return submit(event, "/api/auth/me", "PUT",
                { username: data.get("username"), avatarUrl: data.get("avatarUrl") }, "Профиль сохранён.");
        } },
            h(Field, { label: "Никнейм", name: "username", defaultValue: account.username, maxLength: 255 }),
            h(Field, { label: "URL аватара", name: "avatarUrl", type: "url", required: false, maxLength: 255,
                defaultValue: account.avatarUrl ?? "" }),
            h("button", { className: "action" }, "Сохранить профиль")),
        activity && h(Fragment, null,
            h("p", null, "Турниров сыграно: ", activity.tournamentsPlayed, " · Побед: ", activity.tournamentsWon,
                " · Организовано: ", activity.tournamentsOrganized),
            h("h3", null, "Команды"),
            activity.teams.length ? h("ul", null, activity.teams.map(team =>
                h("li", { key: team.id }, team.name, team.tag && " [" + team.tag + "]", team.captain && " · Капитан"))) :
                h("p", { className: "muted" }, "У тебя пока нет команд."),
            h("h3", null, "Заявки и результаты"),
            activity.applications.length ? h("ul", null, activity.applications.map(application =>
                h("li", { key: application.id }, application.title, " · ", applicantStatuses[application.status],
                    application.place && " · Место " + application.place))) :
                h("p", { className: "muted" }, "У тебя пока нет заявок.")),
        h("details", null, h("summary", null, "Создать команду"),
            h("form", { className: "stack across", onSubmit: event => {
                const data = new FormData(event.currentTarget);
                return submit(event, "/api/teams", "POST", {
                    name: data.get("name"), tag: data.get("tag") || null,
                    membersId: data.get("members").trim() ? data.get("members").split(",").map(Number) : []
                }, "Команда создана.");
            } },
                h(Field, { label: "Название", name: "name", maxLength: 255 }),
                h(Field, { label: "Тег команды", name: "tag", required: false, minLength: 2, maxLength: 10 }),
                h(Field, { label: "ID игроков через запятую", name: "members", required: false, pattern: "[0-9, ]*" }),
                h("button", { className: "action" }, "Создать"))),
        h(Note, { notice }));
}

function TournamentForm({ sports, tournament, timeZone, onSave }) {
    const participation = { SOLO: "Индивидуальный", TEAM: "Командный" };
    const dates = [["regStartDate", "Начало регистрации"], ["regEndDate", "Конец регистрации"],
        ["startDate", "Начало турнира"], ["endDate", "Конец турнира"]];
    function submit(event) {
        event.preventDefault();
        const body = Object.fromEntries(new FormData(event.currentTarget));
        body.sportId = Number(body.sportId);
        body.maxParticipants = Number(body.maxParticipants);
        onSave(body);
    }
    return h("form", { className: "stack across", onSubmit: submit },
        h(Field, { label: "Название", name: "title", maxLength: 255, defaultValue: tournament?.title }),
        h(SelectField, { label: "Дисциплина", name: "sportId",
            options: sports.map(sport => [sport.id, sport.name]), defaultValue: tournament?.sportId }),
        h("div", { className: "grid" },
            h(SelectField, { label: "Формат", name: "format",
                options: Object.entries(formats), defaultValue: tournament?.format }),
            h(SelectField, { label: "Участие", name: "participationType",
                options: Object.entries(participation), defaultValue: tournament?.participationType })),
        h("label", null, "Регламент", h("textarea", { name: "regulations", required: true, rows: 4,
            maxLength: 100000, defaultValue: tournament?.regulations })),
        h("p", { className: "muted" }, "Часовой пояс дат — ", timeZone),
        h("div", { className: "grid" }, dates.map(([name, label]) => h(Field, { key: name, name, label,
            type: "datetime-local", defaultValue: tournament?.[name] }))),
        h(Field, { label: "Максимум участников", name: "maxParticipants", type: "number", min: 2,
            defaultValue: tournament?.maxParticipants ?? 16 }),
        h("button", { className: "action" }, tournament ? "Сохранить изменения" : "Создать турнир"));
}

function MatchCard({ row, tournament, sports, write }) {
    const match = row.match;
    const path = "/api/tournaments/" + tournament.id + "/matches/" + match.id;
    const editable = tournament.organizer && tournament.status === "ONGOING"
        && ["SCHEDULED", "LIVE"].includes(match.status) && match.first && match.second;
    const supportsFaceit = sports.find(sport => sport.id === tournament.sportId)?.supportsFaceit;
    return h("article", { className: "fixture stack" },
        h("p", { className: "muted" }, stages[match.stage] ?? match.stage, " · Раунд ", match.round,
            match.status === "LIVE" && " · В эфире"),
        h("p", { className: "match-line" },
            h("span", null, row.firstName || "Ожидается"), h("strong", null, (match.score1 ?? "–") + " : " + (match.score2 ?? "–")),
            h("span", null, row.secondName || (match.bye ? "Пропуск" : "Ожидается"))),
        row.winnerName && h("p", null, "Победитель — ", row.winnerName),
        row.technicalReason && h("p", null, "Техническое поражение — ", row.technicalReason),
        editable && h("details", null, h("summary", null, "Управление матчем"),
            h("form", { className: "stack across", onSubmit: event => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                write(path + "/score", "PUT", { score1: Number(data.get("score1")), score2: Number(data.get("score2")),
                    finished: event.nativeEvent.submitter?.value === "finish" });
            } },
                h("div", { className: "grid" },
                    h(Field, { label: row.firstName, name: "score1", type: "number", min: 0, defaultValue: match.score1 ?? 0 }),
                    h(Field, { label: row.secondName, name: "score2", type: "number", min: 0, defaultValue: match.score2 ?? 0 })),
                h("div", { className: "actions" },
                    h("button", { className: "action secondary", value: "live" }, "Обновить счёт"),
                    h("button", { className: "action", value: "finish" }, "Завершить матч"))),
            h("form", { className: "stack across", onSubmit: event => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                write(path + "/technical-loss", "POST", { loserSlot: Number(data.get("loser")), reason: data.get("reason") });
            } },
                h(SelectField, { label: "Техническое поражение", name: "loser",
                    options: [[1, row.firstName], [2, row.secondName]] }),
                h(Field, { label: "Причина для протокола", name: "reason", maxLength: 2000 }),
                h("button", { className: "action secondary" }, "Зафиксировать поражение")),
            supportsFaceit && h("form", { className: "stack across", onSubmit: event => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                write(path + "/faceit", "PUT", { matchId: data.get("matchId"), faction1Slot: Number(data.get("slot")) });
            } },
                h(Field, { label: "ID матча FACEIT", name: "matchId", defaultValue: match.faceitId ?? "" }),
                h(SelectField, { label: "Первая сторона FACEIT", name: "slot", defaultValue: match.faceitFaction1Slot,
                    options: [[1, row.firstName], [2, row.secondName]] }),
                h("button", { className: "action secondary" }, "Привязать FACEIT"))));
}

function TournamentDetails({ id, session, sports, timeZone, onListChanged, onClose }) {
    const signedIn = Boolean(session);
    const path = "/api/tournaments/" + id;
    const [info, setInfo] = useState(null);
    const [own, setOwn] = useState([]);
    const [applications, setApplications] = useState([]);
    const [participants, setParticipants] = useState([]);
    const [teams, setTeams] = useState([]);
    const [matches, setMatches] = useState([]);
    const [results, setResults] = useState([]);
    const [notice, setNotice] = useState(null);
    const [busy, setBusy] = useState(false);

    const live = useCallback(async () => {
        const [fixtures, standings] = await Promise.all([api(path + "/matches"), api(path + "/results")]);
        setMatches(fixtures);
        setResults(standings);
    }, [path]);

    const load = useCallback(async () => {
        const [tournament, approved] = await Promise.all([api(path), readPages(path + "/participants")]);
        setInfo(tournament);
        setParticipants(approved);
        await Promise.all([
            live(),
            signedIn && readPages(path + "/applications/mine").then(setOwn),
            signedIn && tournament.organizer && readPages(path + "/applications").then(setApplications),
            signedIn && tournament.participationType === "TEAM" && api("/api/teams/mine").then(setTeams)
        ]);
    }, [path, signedIn, live]);

    useEffect(() => {
        const error = failure => setNotice({ kind: "error", message: failure.message });
        load().catch(error);
        return watchMatches(id, () => load().catch(error));
    }, [id, load]);

    async function write(url, method, body) {
        if (busy) return;
        setBusy(true);
        try {
            await api(url, { method, body });
            onListChanged();
            if (method === "DELETE" && url === path) { onClose(); return; }
            await load();
            setNotice({ kind: "success", message: "Изменения сохранены." });
        } catch (error) {
            setNotice({ kind: "error", message: error.message });
        } finally {
            setBusy(false);
        }
    }

    function applicationRow(item, showActions) {
        return h("li", { key: item.id },
            h("span", null, item.participantName ?? item.teamName, " · ", applicantStatuses[item.status]),
            h("div", { className: "actions" },
                showActions && item.status === "PENDING" && ["approve", "reject"].map(operation =>
                    h("button", { key: operation, className: "action secondary", disabled: busy,
                        onClick: () => write("/api/applications/" + item.id + "/" + operation, "POST") },
                    operation === "approve" ? "Одобрить" : "Отклонить")),
                item.canWithdraw && h("button", { className: "action secondary", disabled: busy,
                    onClick: () => write("/api/applications/" + item.id, "DELETE") }, "Отозвать")));
    }

    if (!info) return h(Note, { notice });
    const transitions = { DRAFT: [["REGISTRATION", "Открыть регистрацию"], ["CANCELLED", "Отменить"]],
        REGISTRATION: [["ONGOING", "Начать турнир"], ["CANCELLED", "Отменить"]], ONGOING: [["FINISHED", "Завершить турнир"]] };
    const teamEvent = info.participationType === "TEAM";
    return h("section", { className: "panel across" },
        h("div", { className: "section-title" }, h("h2", null, info.title),
            h("button", { className: "action secondary", onClick: onClose }, "К списку")),
        h("p", { className: "muted" }, info.sportName, " · ", formats[info.format], " · ", tournamentStatuses[info.status]),
        h("p", null, "Организатор — ", info.organizerName, " · Участников ", info.approvedParticipants, "/", info.maxParticipants),
        h("p", null, "Начало — ", info.startDate.replace("T", " "), " (", timeZone, ")"),
        h("details", null, h("summary", null, "Регламент"), h("p", { className: "regulations" }, info.regulations)),
        h(Note, { notice }),
        info.organizer && h("div", { className: "actions" },
            (transitions[info.status] ?? []).map(([status, label]) => h("button", {
                key: status, className: "action", disabled: busy,
                onClick: () => write(path + "/status", "PATCH", { status })
            }, label)),
            info.canEdit && h("button", { className: "action secondary", disabled: busy,
                onClick: () => { if (confirm("Удалить турнир и его заявки?")) write(path, "DELETE"); }
            }, "Удалить турнир")),
        info.canEdit && h("details", null, h("summary", null, "Редактировать турнир"),
            h(TournamentForm, { sports, tournament: info, timeZone, onSave: body => write(path, "PUT", body) })),
        signedIn && info.registrationOpen && (!teamEvent || teams.length > 0) && h("form", { className: "stack across",
            onSubmit: event => {
                event.preventDefault();
                const data = new FormData(event.currentTarget);
                const entrant = teamEvent ? { teamId: Number(data.get("teamId")) } : { userId: session.account.id };
                write("/api/applications", "POST", { tournamentId: id, regulationsAccepted: true, ...entrant });
            } },
            teamEvent && h(SelectField, { label: "Команда", name: "teamId", options: teams.map(team => [team.id, team.name]) }),
            h("label", { className: "check" }, h("input", { type: "checkbox", required: true }), "Принимаю регламент"),
            h("button", { className: "action", disabled: busy }, "Подать заявку")),
        own.length > 0 && h(Fragment, null, h("h3", null, "Мои заявки"), h("ul", { className: "roster" },
            own.map(item => applicationRow(item, false)))),
        info.organizer && applications.length > 0 && h(Fragment, null, h("h3", null, "Заявки"),
            h("ul", { className: "roster" }, applications.map(item => applicationRow(item, true)))),
        participants.length > 0 && h("details", null, h("summary", null, "Участники"),
            h("ul", null, participants.map(item => h("li", { key: item.id }, item.participantName ?? item.teamName,
                info.organizer && " · заявка #" + item.id)))),
        matches.length > 0 && h(Fragment, null, h("h3", null, "Матчи"),
            info.organizer && info.status === "ONGOING" && !matches.some(row => !row.match.bye && row.match.status !== "SCHEDULED") &&
                h("form", { className: "stack", onSubmit: event => {
                    event.preventDefault();
                    const participantOrder = new FormData(event.currentTarget).get("order").split(",").map(Number);
                    write(path + "/matches/first-round", "PUT", { participantOrder });
                } },
                    h(Field, { name: "order", label: "Порядок посева — ID заявок через запятую",
                        pattern: "[0-9, ]+", defaultValue: participants.map(item => item.id).join(", ") }),
                    h("button", { className: "action secondary", disabled: busy }, "Изменить посев")),
            h("div", { className: "grid" }, matches.map(row => h(MatchCard, { key: row.match.id, row, tournament: info, sports, write })))),
        results.length > 0 && h(Fragment, null, h("h3", null, "Турнирная таблица"),
            h("div", { className: "table-wrap" }, h("table", null,
                h("thead", null, h("tr", null, ["Место", "Участник", "Победы", "Ничьи", "Поражения", "Очки"]
                    .map(label => h("th", { key: label, scope: "col" }, label)))),
                h("tbody", null, results.map(row => h("tr", { key: row.participantId },
                    [row.place, row.name, row.wins, row.draws, row.losses, row.points]
                        .map((value, index) => h("td", { key: index }, value)))))))));
}

async function readPages(path) {
    const items = [];
    let page = 0;
    let totalPages;
    do {
        const query = path.includes("?") ? "&" : "?";
        const result = await api(path + query + "size=100&page=" + page);
        items.push(...result.content);
        totalPages = result.totalPages;
        page++;
    } while (page < totalPages);
    return items;
}

function TournamentWorkspace({ session }) {
    const [sports, setSports] = useState([]);
    const [timeZone, setTimeZone] = useState("");
    const [tournaments, setTournaments] = useState([]);
    const [selected, setSelected] = useState(null);
    const [filter, setFilter] = useState("");
    const [notice, setNotice] = useState(null);
    const [creating, setCreating] = useState(false);

    const error = useCallback(failure => setNotice({ kind: "error", message: failure.message }), []);
    const load = useCallback(() => readPages("/api/tournaments" + (filter ? "?status=" + filter : ""))
        .then(setTournaments).catch(error), [filter, error]);

    useEffect(() => {
        api("/api/sports").then(setSports).catch(error);
        api("/api/tournaments/options").then(options => setTimeZone(options.timeZone)).catch(error);
    }, [error]);
    useEffect(() => { load(); }, [load]);

    async function create(body) {
        try {
            const tournament = await api("/api/tournaments", { body });
            setSelected(tournament.id);
            setCreating(false);
            setNotice(null);
            load();
        } catch (failure) { error(failure); }
    }

    return h(Fragment, null,
        h("div", { className: "heading section-title" }, h("h1", null, "Турниры"),
            session && h("button", { className: "action", onClick: () => { setSelected(null); setCreating(!creating); } },
                creating ? "Закрыть форму" : "Создать турнир")),
        h(Note, { notice }),
        creating && h("section", { className: "panel across" },
            h("h2", null, "Новый турнир"), h(TournamentForm, { sports, timeZone, onSave: create })),
        selected ? h(TournamentDetails, { key: selected + ":" + (session?.account.id ?? ""), id: selected, session, sports,
            timeZone, onListChanged: load, onClose: () => setSelected(null) }) :
            h(Fragment, null,
                h(SelectField, { label: "Статус", value: filter, onChange: event => setFilter(event.target.value),
                    options: [["", "Все турниры"], ...Object.entries(tournamentStatuses)] }),
                tournaments.length ? h("div", { className: "grid across" },
                    tournaments.map(item => h("article", { className: "panel", key: item.id },
                        h("h2", null, item.title),
                        h("p", { className: "muted" }, item.sportName, " · ", tournamentStatuses[item.status]),
                        h("button", { className: "action secondary", onClick: () => {
                            setCreating(false);
                            setSelected(item.id);
                        } }, "Открыть турнир")))) : h("p", { className: "across muted" }, "Турниров пока нет.")));
}
