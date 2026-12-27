import React, { useEffect, useState } from 'react'
import { createRoot } from 'react-dom/client'
import 'bootstrap/dist/css/bootstrap.min.css'
import './styles.css'
import { request, predictionTarget } from './client.js'
import { useMatch } from './useMatch.js'
import { useSession } from './useSession.js'
import WicketAlerts from './WicketAlerts.jsx'

const matchPath = '/matches/demo'
const buckets = ['0-5', '6-10', '11+']

function Notice({ text }) {
  return text && <p className="notice mb-2" role="status">{text}</p>
}

function useAction() {
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  async function run(action) {
    setBusy(true)
    setMessage('')
    try { await action(setMessage) }
    catch (error) { setMessage(error.message) }
    finally { setBusy(false) }
  }
  return { busy, message, run }
}

function Auth({ onSession }) {
  const [signup, setSignup] = useState(false)
  const { busy, message, run } = useAction()

  function submit(event) {
    event.preventDefault()
    const body = Object.fromEntries(new FormData(event.currentTarget))
    run(async () => onSession(await request('/auth/' + (signup ? 'signup' : 'login'), { method: 'POST', body })))
  }

  return <section className="panel auth-panel" id="account">
    <h2>{signup ? 'Create an account' : 'Sign in'}</h2>
    <p className="muted">Join the chat and make over predictions.</p>
    <form className="d-grid gap-2" onSubmit={submit}>
      {signup && <label>Name<input className="form-control" name="name" autoComplete="name" required maxLength={80} /></label>}
      <label>Email<input className="form-control" name="email" type="email" autoComplete="email" required /></label>
      <label>Password<input className="form-control" name="password" type="password"
        autoComplete={signup ? 'new-password' : 'current-password'}
        minLength={signup ? 8 : undefined} maxLength={72} required /></label>
      <Notice text={message} />
      <button className="btn btn-primary" disabled={busy}>{busy ? 'Working…' : signup ? 'Create account' : 'Sign in'}</button>
      <button className="btn btn-link" type="button" onClick={() => setSignup(!signup)}>
        {signup ? 'Back to sign in' : 'Create an account'}
      </button>
    </form>
  </section>
}

function Scoreboard({ match, score, connection, session }) {
  return <section className="scoreboard" aria-labelledby="match-title">
    <div className="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-3">
      <span className={`connection ${connection === 'Live' ? 'online' : ''}`} role="status">{connection}</span>
      <span className="match-format">5 overs per innings</span>
    </div>
    <h1 id="match-title">{match?.name || 'Mumbai Falcons vs Chennai Comets'}</h1>
    {score ? <>
      <p className="team">{score.battingTeam} <span>· Innings {score.innings}</span></p>
      <div className="score-row" role="status" aria-atomic="true" aria-label={`${score.runs} runs for ${score.wickets} wickets`}>
        {score.runs}<span>/{score.wickets}</span>
      </div>
      <dl className="d-flex flex-wrap gap-4 mb-0 score-facts">
        <div><dt>Overs</dt><dd>{score.overs} / 5</dd></div>
        <div><dt>Run rate</dt><dd>{score.runRate.toFixed(2)}</dd></div>
        <div><dt>Last delivery</dt><dd>{score.outcome}</dd></div>
      </dl>
      {score.inningsComplete && <p className="mb-0 mt-3">Innings complete</p>}
    </> : <p className="mb-0" role="status">{match ? 'Waiting for the first delivery…' : 'Loading the scorecard…'}</p>}
    {session && <WicketAlerts token={session.token} score={score} connection={connection} />}
  </section>
}

function Feed({ feed, commentary }) {
  return <section className="panel">
    <h2>Ball-by-ball</h2>
    {feed.length === 0 && <p className="muted mb-0">Deliveries will appear here as play begins.</p>}
    <ol className="list-unstyled mb-0 feed" tabIndex={0} aria-label="Recent deliveries">
      {[...feed].reverse().map(ball => <li key={ball.seq}>
        <span className={`outcome ${ball.wicket ? 'wicket' : ''}`}>{ball.outcome}</span>
        <div>
          <strong>{ball.batter}</strong>
          <span className="muted small d-block">Innings {ball.innings} · {ball.overs} overs · Ball #{ball.seq}</span>
          <p className="mb-0 mt-1">{commentary[ball.seq]?.text || 'Commentary pending…'}</p>
          {commentary[ball.seq]?.aiGenerated && <small className="muted">AI commentary</small>}
        </div>
      </li>)}
    </ol>
  </section>
}

function Predictions({ target, session }) {
  const { busy, message, run } = useAction()
  const [bucket, setBucket] = useState('')
  const [accepted, setAccepted] = useState(false)
  const [checking, setChecking] = useState(Boolean(session))
  const [lookupError, setLookupError] = useState('')
  const { innings, over } = target

  useEffect(() => {
    if (!session) return
    let active = true
    request(matchPath + '/predictions?' + new URLSearchParams({ innings, over }), { token: session.token })
      .then(saved => {
        if (!active || !saved.bucket) return
        setBucket(saved.bucket)
        setAccepted(true)
      })
      .catch(() => { if (active) setLookupError('Could not check your saved prediction.') })
      .finally(() => { if (active) setChecking(false) })
    return () => { active = false }
  }, [session, innings, over])

  function submit(event) {
    event.preventDefault()
    run(async () => {
      await request(matchPath + '/predictions', { method: 'POST', token: session.token, body: { ...target, bucket } })
      setAccepted(true)
    })
  }

  return <section className="panel">
    <h2>Predict the next over</h2>
    <p className="muted">Innings {target.innings} · Over {target.over}</p>
    <p>Earn 10 points for an exact bucket or 3 for an adjacent bucket.</p>
    <form onSubmit={submit}>
      <fieldset disabled={!session || checking || busy || accepted}>
        <legend className="visually-hidden">Runs in the next over</legend>
        <div className="d-flex gap-2 mb-3">
          {buckets.map(option => <label className={'bucket ' + (bucket === option ? 'selected' : '')} key={option}>
            <input type="radio" name="bucket" value={option} checked={bucket === option}
              onChange={() => setBucket(option)} required /> {option}
          </label>)}
        </div>
        <button type="submit" className="btn btn-primary" disabled={!bucket}>Submit prediction</button>
      </fieldset>
      {!session && <p className="muted mb-0 mt-2">Sign in to predict.</p>}
      <Notice text={accepted ? `Prediction saved for innings ${innings}, over ${over}.` : message || lookupError} />
    </form>
  </section>
}

function Leaderboard({ ranks }) {
  return <section className="panel">
    <h2>Leaderboard</h2>
    {ranks.length === 0 ? <p className="muted mb-0">Rankings appear after the first predictions are scored.</p> :
      <table className="table table-sm align-middle mb-0">
        <thead><tr><th scope="col">Rank</th><th scope="col">Fan</th>
          <th scope="col" className="text-end">Points</th></tr></thead>
        <tbody>{ranks.map((rank, index) => <tr key={index}><td>{index + 1}</td><th scope="row">{rank.name}</th>
          <td className="text-end">{rank.points}</td></tr>)}</tbody>
      </table>}
  </section>
}

function Chat({ chat, session }) {
  const { busy, message, run } = useAction()
  const [text, setText] = useState('')
  function submit(event) {
    event.preventDefault()
    if (!session || !text.trim()) return
    run(async () => {
      await request(matchPath + '/chat', { method: 'POST', token: session.token, body: { text } })
      setText('')
    })
  }
  return <section className="panel">
    <h2>Fan chat</h2>
    <div className="chat-log" role="log" aria-label="Recent fan messages" tabIndex={0}>
      {chat.length === 0 && <p className="muted">No messages yet.</p>}
      {chat.map(item => <p key={item.id}><strong>{item.author}</strong> {item.text}</p>)}
    </div>
    <form onSubmit={submit}>
      <label className="w-100">Message
        <input className="form-control" disabled={!session || busy} value={text} maxLength={500}
          onChange={event => setText(event.target.value)} placeholder={session ? 'Write a message' : 'Sign in to join the chat'} />
      </label>
      <button className="btn btn-primary mt-2" disabled={!session || busy || !text.trim()}>{busy ? 'Checking…' : 'Send'}</button>
    </form>
    <Notice text={message} />
  </section>
}

function Ask() {
  const { busy, message, run } = useAction()
  const [question, setQuestion] = useState('')
  const SpeechRecognition = window.SpeechRecognition || window.webkitSpeechRecognition
  const [voiceStatus, setVoiceStatus] = useState('')

  function submit(event) {
    event.preventDefault()
    run(async setMessage => {
      const { answer } = await request(matchPath + '/ask', { method: 'POST', body: { question } })
      setMessage(answer)
    })
  }

  function speak() {
    try {
      const recognition = new SpeechRecognition()
      recognition.lang = 'en-IN'
      recognition.onresult = event => setQuestion(event.results[0][0].transcript.slice(0, 300))
      recognition.onerror = () => setVoiceStatus('Voice input was unavailable.')
      recognition.onend = () => setVoiceStatus(current => current === 'Listening…' ? '' : current)
      recognition.start()
      setVoiceStatus('Listening…')
    } catch { setVoiceStatus('Voice input was unavailable.') }
  }

  return <section className="panel">
    <h2>Ask the Match</h2>
    <p className="muted">Ask about this innings in English, Hindi or Hinglish. Try “Who hit the last boundary?”</p>
    <form onSubmit={submit}>
      <label className="w-100">Question<input className="form-control" value={question} maxLength={300}
        placeholder="Who is the top scorer?" onChange={event => setQuestion(event.target.value)} required /></label>
      <div className="d-flex gap-2 mt-2">
        <button className="btn btn-primary" disabled={busy || !question.trim()}>{busy ? 'Checking…' : 'Ask'}</button>
        {SpeechRecognition && <button className="btn btn-outline-secondary" disabled={voiceStatus === 'Listening…'}
          type="button" onClick={speak}>Use microphone</button>}
      </div>
    </form>
    <Notice text={voiceStatus || message} />
  </section>
}

function App() {
  const live = useMatch()
  const [session, setSession] = useSession()
  const admin = useAction()
  const target = live.score ? predictionTarget(live.score) : live.match?.predictionTarget || predictionTarget(null)

  return <>
    <header className="site-header">
      <div className="shell d-flex justify-content-between align-items-center gap-3">
        <a href="/" className="brand">Krikbuzz <span>Live</span></a>
        {session ? <div className="d-flex align-items-center gap-2">
          <span className="user-name">{session.user.name}</span>
          <button className="btn btn-sm btn-outline-light" onClick={() => setSession(null)}>Sign out</button>
        </div> : <a className="btn btn-sm btn-outline-light" href="#account">Sign in</a>}
      </div>
    </header>
    <main className="shell py-4">
      <Scoreboard {...live} session={session} />
      <Notice text={live.error} />
      {session?.user.role === 'admin' && <div className="my-3">
        <button className="btn btn-outline-secondary" disabled={admin.busy} onClick={() =>
          admin.run(async () => request(matchPath + '/simulate', { method: 'POST', token: session.token }))
        }>Simulate delivery</button>
        <Notice text={admin.message} />
      </div>}
      <div className="dashboard mt-3">
        <div className="stack">
          {live.summary && <section className="panel">
            <h2>Innings {live.summary.innings} highlights</h2>
            <ul className="mb-0">{live.summary.highlights.map(line => <li key={line}>{line}</li>)}</ul>
          </section>}
          <Feed {...live} /><Chat key={session?.user.email} chat={live.chat} session={session} />
        </div>
        <div className="stack">
          <Predictions key={`${session?.user.email}-${target.innings}-${target.over}`}
            target={target} session={session} />
          <Leaderboard ranks={live.ranks} />
          <Ask />
          {!session && <Auth onSession={setSession} />}
        </div>
      </div>
    </main>
  </>
}

createRoot(document.getElementById('root')).render(<App />)
if ('serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register(import.meta.env.PROD ? '/sw.js' : '/sw.js?dev')
      .catch(() => { /* The live view also works without offline caching. */ })
  })
}
