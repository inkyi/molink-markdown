import { writeFile } from 'node:fs/promises'
import assert from 'node:assert/strict'
import { setTimeout as wait } from 'node:timers/promises'

export async function benchmark({target, send, click, url}) {
    async function evaluate(expression) {
        const {result, exceptionDetails} = await send('Runtime.evaluate', {expression, awaitPromise:true, returnByValue:true})
        assert.ok(!exceptionDetails, exceptionDetails?.exception?.description)
        return result.value
    }
    for (const size of [102400, 1048576]) {
        await send('Page.navigate', {url:'about:blank'})
        await send('Page.navigate', {url:url + '/#' + size})
        await wait(500)
        await evaluate(`new Promise((resolve,reject) => {
            function ready() {
                if (document.documentElement.dataset.ready) resolve(true)
                else requestAnimationFrame(ready)
            }
            ready()
            setTimeout(() => reject(Error("基准页面未就绪")),10000)
        })`)
        await wait(1800)
        await click(60, 16)
        await evaluate(`window.dispatchEvent(new Event('position'))`)
        await wait(2000)
        assert.equal(await evaluate('document.documentElement.dataset.count'), '0')
        // 每次由调试协议提交一个汉字，等待正文回调和随后的两次动画帧。
        await evaluate(`
            window.tasks = []
            window.observer = new PerformanceObserver(list => tasks.push(...list.getEntries().map(t=>t.duration)))
            observer.observe({entryTypes:['longtask']})
            window.observeInput = n => {
                const start = performance.now()
                window.done = new Promise((resolve,reject) => {
                    const timeout = setTimeout(()=>reject(Error('未收到正文回调 '+n)),5000)
                    const listener = new MutationObserver(() => {
                        if (+document.documentElement.dataset.count !== n) return
                        listener.disconnect()
                        clearTimeout(timeout)
                        const published = performance.now() - start
                        requestAnimationFrame(()=>requestAnimationFrame(()=>resolve([published, performance.now()-start])))
                    })
                    listener.observe(document.documentElement,{attributes:true,attributeFilter:['data-count']})
                })
            }
            true`)
        const profiling = process.env.MME_PROFILE === '1' && size === 1048576
        if (profiling) {
            await send('Profiler.enable')
            await send('Profiler.start')
        }
        const rows = []
        for (let i = 1; i <= 36; i++) {
            if (i === 6) {
                await wait(800)
                await evaluate('tasks.length = 0')
            }
            await evaluate('observeInput(' + i + ')')
            await send('Input.insertText', {text:'字'})
            const row = await evaluate('window.done')
            if (i > 5) rows.push(row)
        }
        await wait(1000)
        if (profiling) {
            const { profile } = await send('Profiler.stop')
            await writeFile('logs/' + target + '.cpuprofile', JSON.stringify(profile))
            await send('Profiler.disable')
        }
        const tasks = await evaluate('observer.disconnect(); tasks')
        for (const [index, label] of ['publish','frame2'].entries()) {
            const values = rows.map(row => row[index]).sort((a,b) => a-b)
            assert.equal(values.length,31)
            console.log('PERF',target,size,label,'n=31 p50_ms',values[15],'p95_ms',values[29],'max_ms',values[30])
        }
        console.log('PERF',target,size,'longtasks',tasks.length,'max_ms',Math.max(0,...tasks))
        for (const text of ['qu', '']) {
            await send('Input.imeSetComposition', {text,selectionStart:text.length,selectionEnd:text.length})
            await wait(180)
        }
        await evaluate("window.dispatchEvent(new Event('verify'))")
        assert.equal(await evaluate('document.documentElement.dataset.jump'), '1')
        await wait(500)
        for (const text of ['zh','zhong']) {
            await send('Input.imeSetComposition',{text,selectionStart:text.length,selectionEnd:text.length})
            await wait(160)
        }
        await send('Input.insertText',{text:'中'})
        await wait(400)
        await evaluate("window.dispatchEvent(new Event('historyCheck'))")
        assert.equal(await evaluate('document.documentElement.dataset.history'), '1')
        console.log(target, size, 'IME undo/redo steps', await evaluate('document.documentElement.dataset.steps'))
        // 跳转后的原生全选必须覆盖两端隐藏区。
        await wait(300)
        const modifiers = await evaluate("navigator.platform.startsWith('Mac') ? 4 : 2")
        for (const type of ['rawKeyDown', 'keyUp']) {
            await send('Input.dispatchKeyEvent',{type,key:'a',code:'KeyA',windowsVirtualKeyCode:65,modifiers})
        }
        await wait(400)
        await evaluate("window.dispatchEvent(new Event('selectionCheck'))")
        const [start,end,length] = (await evaluate('document.documentElement.dataset.all')).split(':').map(Number)
        assert.deepEqual([start,end], [0,length])
    }
}
