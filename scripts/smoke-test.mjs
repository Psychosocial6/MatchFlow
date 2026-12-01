import assert from "node:assert/strict";
import { once } from "node:events";
import { setTimeout as delay } from "node:timers/promises";
import { randomUUID } from "node:crypto";

const base = (process.env.MATCHFLOW_TEST_URL ?? "http://localhost:80").replace(/\/$/, "");
const mail = (process.env.MAILPIT_TEST_URL ?? "http://localhost:8025").replace(/\/$/, "");
const run = randomUUID().slice(0, 10);
const password = "LocalOnlyPass2026";
const newPassword = "LocalNewPass2026";

async function request(path, { method, body, token, cookie, browser, status = 200 } = {}) {
    const headers = {};
    if (body !== undefined) headers["Content-Type"] = "application/json";
    if (token) headers.Authorization = "Bearer " + token;
    if (cookie) headers.Cookie = cookie;
    if (browser) headers["X-MatchFlow-Session"] = "cookie";
    const response = await fetch(base + path, {
        method: method ?? (body === undefined ? "GET" : "POST"), headers,
        body: body === undefined ? undefined : JSON.stringify(body)
    });
    const text = await response.text();
    assert.equal(response.status, status, path + " " + text);
    return {
        headers: response.headers,
        data: text && response.headers.get("content-type")?.includes("json") ? JSON.parse(text) : text
    };
}

async function link(email, field) {
    for (let attempt = 0; attempt < 30; attempt++) {
        const { messages } = await fetch(mail + "/api/v1/messages").then(response => response.json());
        for (const summary of messages.filter(message => message.To.some(recipient => recipient.Address === email))) {
            const message = await fetch(mail + "/api/v1/message/" + summary.ID).then(response => response.json());
            const match = message.Text.match(new RegExp("[?&]" + field + "=([A-Za-z0-9_-]{43})"));
            if (match) return match[1];
        }
        await delay(250);
    }
    throw new Error("Missing test email for " + email + " with parameter " + field);
}

async function register(index) {
    const username = "smoke-" + run + "-" + index;
    const email = username + "@matchflow.test";
    await request("/api/auth/register", { body: { username, email, password }, status: 201 });
    await request("/api/auth/login", { body: { email, password }, status: 401 });
    await request("/api/auth/verify-email?token=" + await link(email, "token"));
    const { data } = await request("/api/auth/login", { body: { email, password } });
    const token = data.accessToken;
    const { data: user } = await request("/api/auth/me", { token });
    return { token, email, id: user.id };
}

async function subscribe(tournamentId) {
    const endpoint = new URL("/match-updates", base);
    endpoint.protocol = endpoint.protocol === "https:" ? "wss:" : "ws:";
    const socket = new WebSocket(endpoint, "v12.stomp");
    await once(socket, "open", { signal: AbortSignal.timeout(5000) });
    const connected = once(socket, "message", { signal: AbortSignal.timeout(5000) });
    socket.send("CONNECT\naccept-version:1.2\nhost:localhost\n\n\0");
    assert.match((await connected)[0].data, /^CONNECTED/);
    socket.send("SUBSCRIBE\nid:smoke\ndestination:/topic/tournaments/" + tournamentId + "\n\n\0");
    await delay(200);
    return socket;
}

const owner = await register(0);
const participants = [];
for (let index = 1; index <= 5; index++) participants.push(await register(index));
const [first, second] = participants;

await request("/api/auth/password-reset/request", { body: { email: owner.email }, status: 202 });
const resetToken = await link(owner.email, "resetToken");
await request("/api/auth/password-reset/confirm", { body: { token: resetToken, password: newPassword }, status: 204 });
await request("/api/auth/password-reset/confirm", { body: { token: resetToken, password }, status: 400 });
await request("/api/auth/login", { body: { email: owner.email, password }, status: 401 });
const browser = await request("/api/auth/login", { body: { email: owner.email, password: newPassword }, browser: true });
assert.equal(browser.data.accessToken, null);
assert.match(browser.headers.get("set-cookie"), /HttpOnly/i);
const cookie = browser.headers.get("set-cookie").split(";")[0];
assert.equal((await request("/api/auth/me", { cookie })).data.id, owner.id);
await request("/api/auth/me", { method: "PUT", cookie, status: 403, body: { username: "invalid" } });
await request("/api/auth/me", { method: "PUT", cookie, browser: true,
    body: { username: "organizer-" + run, avatarUrl: "https://example.com/avatar.png" } });
assert.match((await request("/api/auth/me", { cookie })).data.avatarUrl, /example\.com/);
assert.match((await request("/api/auth/logout", { method: "POST", cookie, browser: true, status: 204 }))
    .headers.get("set-cookie"), /Max-Age=0/i);
await request("/api/auth/me", { status: 401 });
console.log("Email verification, one-time password reset, HttpOnly cookie, profile and logout passed");

const { data: sports } = await request("/api/sports");
const { data: { timeZone } } = await request("/api/tournaments/options");
const zoneDate = new Intl.DateTimeFormat("sv-SE", { timeZone, dateStyle: "short", timeStyle: "medium" });
const hour = 3600000;
const date = delta => zoneDate.format(new Date(Date.now() + delta * hour)).replace(" ", "T");
const sportId = sports.find(sport => sport.supportsFaceit).id;

async function createTournament(format, participationType = "SOLO") {
    const basePayload = { sportId, format, participationType, title: run + " " + format, regulations: "Local smoke test",
        regStartDate: date(-1), regEndDate: date(1), startDate: date(2), endDate: date(3), maxParticipants: 8 };
    const { data } = await request("/api/tournaments", { token: owner.token, status: 201, body: basePayload });
    const path = "/api/tournaments/" + data.id;
    await request(path, { token: owner.token, method: "PUT", body: { ...basePayload, regulations: "Edited" } });
    const status = (name, code = 200) =>
        request(path + "/status", { token: owner.token, method: "PATCH", body: { status: name }, status: code });
    await status("REGISTRATION");
    return { id: data.id, path, status };
}

for (const format of ["SINGLE_ELIMINATION", "DOUBLE_ELIMINATION", "ROUND_ROBIN", "SWISS"]) {
    const tournament = await createTournament(format);
    const { path } = tournament;
    const applicationIds = [];
    for (const participant of participants) {
        const body = { tournamentId: tournament.id, userId: participant.id, regulationsAccepted: true };
        const { data: application } = await request("/api/applications", { token: participant.token, body, status: 201 });
        applicationIds.push(application.id);
        await request("/api/applications/" + application.id + "/approve", { method: "POST", token: owner.token });
    }
    await tournament.status("ONGOING");
    await request("/api/applications", { status: 409, token: first.token,
        body: { tournamentId: tournament.id, userId: first.id, regulationsAccepted: true } });
    await request(path + "/matches/first-round", { method: "PUT", token: owner.token, status: 204,
        body: { participantOrder: applicationIds.toReversed() } });
    const fixtures = async () => (await request(path + "/matches")).data.map(row => row.match);
    const playable = matches => matches.filter(match => match.status !== "FINISHED" && match.first && match.second);
    const score = (match, finished, token = owner.token, status = 204, score2 = 0) => request(path + "/matches/" + match.id + "/score", {
        method: "PUT", token, status, body: { score1: 2, score2, finished }
    });

    const current = playable(await fixtures())[0];
    await score(current, false, first.token, 403);
    const listener = format === "SINGLE_ELIMINATION" ? await subscribe(tournament.id) : null;
    try {
        const update = listener && once(listener, "message", { signal: AbortSignal.timeout(5000) });
        await score(current, false);
        if (update) assert.match((await update)[0].data, /MESSAGE\n/);
        assert.equal((await fixtures()).find(match => match.id === current.id).status, "LIVE");
        await request(path + "/matches/first-round", { method: "PUT", token: owner.token, status: 409,
            body: { participantOrder: applicationIds } });
    } finally { listener?.close(); }

    await tournament.status("FINISHED", 409);
    await request(path + "/matches/" + current.id + "/technical-loss", {
        token: owner.token, status: 204, body: { loserSlot: 2, reason: "Player did not attend" }
    });
    assert.equal((await request(path + "/matches")).data.find(row => row.match.id === current.id).technicalReason,
        "Player did not attend");

    let count = 0;
    for (let open = playable(await fixtures()); open.length; open = playable(await fixtures())) {
        assert.ok(count++ < 15, "bracket must terminate");
        for (const match of open) await score(match, true);
    }
    assert.ok((await fixtures()).every(match => match.status === "FINISHED"));
    await tournament.status("FINISHED");
    const { data: standings } = await request(path + "/results");
    assert.equal(standings.length, participants.length);
    assert.deepEqual(standings.map(row => row.place), [1, 2, 3, 4, 5]);
    console.log(format + " brackets, scoring and standings passed");
}

const teamTournament = await createTournament("SINGLE_ELIMINATION", "TEAM");
const { data: team } = await request("/api/teams", { token: first.token, status: 201,
    body: { name: "Team " + run, tag: run.slice(0, 6), membersId: [second.id] } });
const teamBody = { tournamentId: teamTournament.id, teamId: team.id, regulationsAccepted: true };
await request("/api/applications", { token: second.token, body: teamBody, status: 403 });
const { data: application } = await request("/api/applications", { token: first.token, body: teamBody, status: 201 });
assert.ok((await request("/api/auth/me/activity", { token: second.token })).data.applications.some(row => row.id === application.id));
await request("/api/applications/" + application.id, { method: "DELETE", token: first.token, status: 204 });
await teamTournament.status("CANCELLED");
const { data: summary } = await request("/api/auth/me/activity", { token: owner.token });
assert.equal(summary.tournamentsOrganized, 5);
assert.equal((await request("/api/auth/me/activity", { token: second.token })).data.tournamentsPlayed, 4);
console.log("Team membership, captain permissions, cancellation and profile activity passed");
