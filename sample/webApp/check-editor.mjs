// 从仓库根目录执行。仅使用无头浏览器、临时配置和本地构建产物。
import { spawn } from 'node:child_process'
import { once } from 'node:events'
import { createServer } from 'node:http'
import { mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { extname, join } from 'node:path'
import { setTimeout as wait } from 'node:timers/promises'
import assert from 'node:assert/strict'

const chrome = process.env.CHROME_BIN || 'google-chrome'
const pipeline = process.env.MME_PIPELINE === '1'
const base = pipeline ? 'sample/webApp/build/benchmark' : 'sample/webApp/build'
const types = { '.js': 'text/javascript', '.wasm': 'application/wasm', '.html': 'text/html', '.ttf': 'font/ttf' }
await mkdir(base + '/reports', {recursive:true})

async function exercise(target, server, profile) {
    const child = spawn(chrome, ['--headless', '--disable-background-networking', '--no-first-run',
        '--window-size=1220,820', '--force-device-scale-factor=1', '--remote-debugging-port=0',
        '--user-data-dir=' + profile, 'about:blank'], {stdio:'ignore'})
    await once(child, 'spawn')
    try {
        let port
        for (let i = 0; i < 80 && !port; i++) {
            await wait(100)
            port = (await readFile(join(profile,'DevToolsActivePort'),'utf8').catch(() => '')).split('\n')[0]
        }
        assert.ok(port, '浏览器调试端口没有就绪')
        const pages = await (await fetch('http://127.0.0.1:' + port + '/json/list')).json()
        const ws = new WebSocket(pages.find(p => p.type === 'page').webSocketDebuggerUrl)
        await new Promise((resolve,reject) => { ws.onopen = resolve; ws.onerror = reject })
        let id = 0
        const pending = new Map()
        const errors = []
        ws.onmessage = ({data}) => {
            const message = JSON.parse(data)
            if (message.method === 'Runtime.exceptionThrown') errors.push(message.params.exceptionDetails.text)
            const job = pending.get(message.id)
            if (!job) return
            clearTimeout(job.timer)
            pending.delete(message.id)
            if (message.error) job.reject(new Error(message.error.message))
            else job.resolve(message.result)
        }
        function send(method, params = {}) {
            return new Promise((resolve, reject) => {
                const timer = setTimeout(() => reject(new Error(method + ' 超时')), 15000)
                pending.set(++id, {resolve, reject, timer})
                ws.send(JSON.stringify({id, method, params}))
            })
        }
        const click = async (x,y) => {
            for (const type of ['mousePressed','mouseReleased']) {
                await send('Input.dispatchMouseEvent',{type,x,y,button:'left',clickCount:1})
            }
            await wait(320)
        }
        const shot = async name => {
            const {data} = await send('Page.captureScreenshot')
            await writeFile(base + '/reports/' + target + name + '.png', Buffer.from(data,'base64'))
            return data
        }
        // 在示例代码行内检查背景色，避免只检查 Markdown 字符串而漏掉闪烁。
        async function checkCode(name) {
            const data = await shot(name)
            const expression = "(async()=>{const img=new Image();img.src='data:image/png;base64," + data +
                "';await img.decode();const c=document.createElement('canvas');c.width=210;c.height=26;" +
                "const ctx=c.getContext('2d');ctx.drawImage(img,-220,-496);" +
                "const p=ctx.getImageData(0,0,210,26).data;let count=0;" +
                "for(let i=0;i<p.length;i+=4)if(p[i]===247&&p[i+1]===239&&p[i+2]===232)count++;return count})()"
            const {result} = await send('Runtime.evaluate',{expression,awaitPromise:true})
            assert.ok(result.value > 2000, target + ' ' + name + ' 代码背景缺失')
            if (name === 'Commit6') {
                // 多余拼音会把代码行背景从约 458px 延长到 540px。
                const tail = expression.replace('-220,-496', '-480,-496')
                    .replace('p[i]===247&&p[i+1]===239&&p[i+2]===232','p[i]<160&&p[i+1]<160')
                const extra = await send('Runtime.evaluate', {expression:tail,awaitPromise:true})
                assert.ok(extra.result.value < 20, target + ' 组合输入结束后仍有多余文字')
                assert.ok(result.value > 3000, target + ' 提交后的代码行异常短')
            }
        }
        await send('Runtime.enable')
        if (pipeline) {
            const { benchmark } = await import('../../benchmarks/browser.mjs')
            await benchmark({target, send, click, url:'http://127.0.0.1:' + server.address().port})
            assert.deepEqual(errors, [])
            ws.close()
            return
        }
        await send('Page.navigate', {url:'http://127.0.0.1:' + server.address().port})
        await wait(3500)
        // 仅在独立测试页面替换剪贴板，避免修改用户剪贴板。
        await send('Runtime.evaluate',{expression:"Object.defineProperty(navigator,'clipboard',{value:{writeText:async text=>window.copied=text}})"})
        async function checkedCount(name, y = 409, pause = 250) {
            await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:135,y:400})
            await wait(pause)
            const data = await shot(name)
            const {result} = await send('Runtime.evaluate',{awaitPromise:true,expression:`(async()=>{
                const img = new Image()
                img.src = 'data:image/png;base64,${data}'
                await img.decode()
                const ctx = document.createElement('canvas').getContext('2d')
                ctx.drawImage(img,-220,-${y})
                const p = ctx.getImageData(0,0,53,27).data
                let n=0
                for(let i=0;i<p.length;i+=4) if(p[i]<12 && p[i+1]>=90 && p[i+1]<=115 && p[i+2]>=85 && p[i+2]<=110)n++
                return n
            })()`})
            return result.value
        }
        // 移到加粗按钮，检查工具栏下方出现的深色提示框。
        await send('Input.dispatchMouseEvent',{type:'mouseMoved',x:519,y:68})
        await wait(800)
        const hint = await shot('ToolbarHint')
        const hintPixels = await send('Runtime.evaluate',{awaitPromise:true,expression:`(async()=>{
            const img = new Image()
            img.src = 'data:image/png;base64,${hint}'
            await img.decode()
            const ctx = document.createElement('canvas').getContext('2d')
            ctx.drawImage(img,-484,-88)
            const p = ctx.getImageData(0,0,70,42).data
            let n = 0
            for (let i=0; i<p.length; i+=4) if(p[i]<65 && p[i+1]<80 && p[i+2]<95)n++
            return n
        })()`})
        assert.ok(hintPixels.result.value > 300, '悬停后没有图标说明')
        await click(232,423)
        assert.ok(await checkedCount('Checked7') > 100, '点击未完成项应勾选')
        await click(229,68)
        assert.ok(await checkedCount('Unchecked7') < 40, '撤销后应恢复未完成')
        await click(965,479)
        const copied = await send('Runtime.evaluate',{expression:'window.copied'})
        assert.equal(copied.result.value, 'val weather = "雨后初晴"\n')
        await click(250,479)
        await shot('Language7')
        await click(240,585)
        await shot('Java7')
        await send('Page.reload')
        await wait(3200)
        await send('Emulation.setTouchEmulationEnabled',{enabled:true, maxTouchPoints:2})
        async function touchTask() {
            await send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:232,y:423}]})
            await wait(50)
            await send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]})
        }
        await touchTask()
        assert.ok(await checkedCount('Touch8') > 100, '轻触任务框应切换状态')
        await touchTask()
        assert.ok(await checkedCount('TouchBack8') < 40, '再次轻触应还原')
        await send('Emulation.setTouchEmulationEnabled',{enabled:false})
        await click(545,394)
        for (const ch of 'Test') {
            await send('Input.insertText',{text:ch})
            assert.ok(await checkedCount('TaskKey8' + ch,381,0) > 100, '英文输入时已完成任务框丢失')
        }
        await click(404,510)
        const ime = async text => {
            await send('Input.imeSetComposition',{text,selectionStart:text.length,selectionEnd:text.length})
            await wait(90)
        }
        await ime('zh')
        await ime('zhong')
        await checkCode('Candidate6')
        assert.ok(await checkedCount('StableTasks7',381) > 100, '组词时其他段的任务框应保留')
        await send('Input.insertText',{text:'中'})
        await ime('qu')
        await ime('')
        for (const ch of 'Hello') {
            await send('Input.insertText',{text:ch})
            await checkCode('Key' + ch)
        }
        await wait(220)
        await checkCode('Commit6')
        await click(223,159)
        await click(331,68)
        await click(238,122)
        await click(313,122)
        await click(265,284)
        await send('Input.insertText',{text:'观察'})
        await wait(300)
        await click(354,159)
        await shot('Grid6')
        await click(428,123)
        await click(476,25)
        await shot('TableRead6')
        await send('Page.reload')
        await wait(3200)
        await click(323,141)
        async function pasteGreenImage(width, height) {
            const paste = await send('Runtime.evaluate', {expression:`(() => {
                const canvas = document.createElement('canvas')
                canvas.width = ${width}
                canvas.height = ${height}
                const ctx = canvas.getContext('2d')
                ctx.fillStyle = '#159959'
                ctx.fillRect(0,0,canvas.width,canvas.height)
                const bytes = Uint8Array.from(atob(canvas.toDataURL().split(',')[1]), c => c.charCodeAt(0))
                const data = new DataTransfer()
                data.items.add(new File([bytes], 'leaf.png', {type:'image/png'}))
                const event = new ClipboardEvent('paste', {clipboardData:data,cancelable:true,bubbles:true})
                document.body.dispatchEvent(event)
                return event.defaultPrevented
            })()`})
            assert.ok(paste.result.value)
            await wait(800)
        }
        // 使用有效 PNG，尺寸比默认像素预算多一列，拒绝后仍可正常导入。
        await pasteGreenImage(4001, 4000)
        assert.equal((await imageBounds(await shot('OverBudget'))).right, -1, '超限图片不得显示')
        await send('Page.reload')
        await wait(3200)
        await click(323,141)
        await pasteGreenImage(120, 90)
        await click(271,125)
        await wait(400)
        const resized = await shot('Resize6')
        // 按测试图片的绿色像素定位边界和右下角手柄。
        async function imageBounds(data) {
            const result = await send('Runtime.evaluate', {awaitPromise:true, returnByValue:true, expression:`(async()=>{
                const image = new Image()
                image.src = 'data:image/png;base64,${data}'
                await image.decode()
                const canvas = document.createElement('canvas')
                canvas.width = image.width
                canvas.height = image.height
                const ctx = canvas.getContext('2d')
                ctx.drawImage(image,0,0)
                const p = ctx.getImageData(0,0,image.width,image.height).data
                let left=image.width, right=-1, top=image.height, bottom=-1
                for (let i=0;i<p.length;i+=4) {
                    if (p[i]!==21 || p[i+1]!==153 || p[i+2]!==89) continue
                    const x = (i/4) % image.width
                    const y = Math.floor(i/4/image.width)
                    left = Math.min(left,x)
                    right = Math.max(right,x)
                    top = Math.min(top,y)
                    bottom = Math.max(bottom,y)
                }
                return {left,right,top,bottom,height:bottom-top+1}
            })()`})
            return result.result.value
        }
        const {left,right,top,bottom,height} = await imageBounds(resized)
        assert.ok(Math.abs(left-220) <= 2, '图片应与正文左边缘对齐，实际位置 ' + left)
        assert.ok(top > 175 && bottom < 380 && height > 110, '图片应放大且不覆盖相邻正文')
        const dragX = right
        const dragY = bottom - 9
        await send('Input.dispatchMouseEvent',{type:'mousePressed',button:'left',buttons:1,x:dragX,y:dragY,clickCount:1})
        for (let i=1;i<=6;i++) {
            await send('Input.dispatchMouseEvent',{type:'mouseMoved',button:'left',buttons:1,x:dragX-14*i,y:dragY})
            await wait(55)
        }
        await send('Input.dispatchMouseEvent',{type:'mouseReleased',button:'left',buttons:0,x:dragX-84,y:dragY,clickCount:1})
        await wait(450)
        const smaller = await shot('Drag7')
        const reduced = (await imageBounds(smaller)).height
        assert.ok(reduced > 15 && reduced < height - 15, '拖动应缩小图片，实际高度 ' + reduced)
        await click(229,68)
        assert.equal((await imageBounds(await shot('UndoDrag7'))).height,height)
        await send('Page.reload')
        await wait(3200)
        // 保留原生接口用于拒绝权限的回归。成功分支始终使用页面内存，不接触系统剪贴板。
        await send('Runtime.evaluate',{expression:"window.nativeClipboard=navigator.clipboard;Object.defineProperty(navigator,'clipboard',{value:{writeText:async text=>window.copied=text,readText:async ()=>'剪贴板8'}})"})
        await click(404,510)
        await send('Input.dispatchMouseEvent',{type:'mouseWheel',x:741,y:68,deltaX:1200,deltaY:0})
        await wait(450)
        await shot('Toolbar8')
        await click(952,68)
        await click(965,479)
        const plain = await send('Runtime.evaluate',{expression:'window.copied'})
        assert.ok(plain.result.value?.includes('剪贴板8'), '纯文本粘贴后复制正文失败 ' + plain.result.value)
        await wait(1600)
        await send('Browser.setPermission', {
            permission:{name:'clipboard-read'}, setting:'denied', origin:'http://127.0.0.1:' + server.address().port,
        })
        const permission = await send('Runtime.evaluate',{awaitPromise:true,
            expression:"navigator.permissions.query({name:'clipboard-read'}).then(p=>p.state)"})
        assert.equal(permission.result.value, 'denied')
        await send('Runtime.evaluate',{expression:`navigator.clipboard.readText=async()=>{
            try { await window.nativeClipboard.readText() }
            catch(e) { window.denied=e.name; throw e }
        };window.copied=null`})
        await click(952,68)
        await shot('Denied9')
        await click(965,479)
        const denied = await send('Runtime.evaluate',{expression:"window.denied === 'NotAllowedError' && window.copied" })
        assert.equal(denied.result.value, plain.result.value, '拒绝读取时正文必须不变')
        // 在同一个临时页面打开智能粘贴，用内存 Blob 验证浏览器多格式读取及实际回写。
        await wait(1600)
        await click(729, 24)
        await send('Runtime.evaluate', {expression:`navigator.clipboard.read=async()=>[{
            types:['text/plain','text/html'],
            getType:async type=>new Blob([type==='text/html'?'<b>富文本</b>':'回退'],{type})
        }];window.copied=null`})
        await click(404,510)
        await click(952,68)
        await wait(500)
        await click(965,479)
        const smart = await send('Runtime.evaluate',{expression:'window.copied'})
        assert.ok(smart.result.value?.includes('**富文本**'), '智能粘贴未转换 HTML ' + smart.result.value)
        assert.deepEqual(errors, [])
        ws.close()
        console.log(target + ' 代码背景及图片边界检查通过，组合输入与表格结果已截图')
    } finally {
        if (child.exitCode === null && child.signalCode === null) {
            const exited = once(child,'exit')
            child.kill()
            await exited
        }
    }
}

// 默认跑两个目标。持续集成可分别运行，便于一个目标失败后继续检查另一个。
const targets = ['js', 'wasmJs']
const selected = process.argv[2]
if (selected !== undefined && !targets.includes(selected)) throw new Error('Expected js or wasmJs')
for (const target of selected === undefined ? targets : [selected]) {
    const root = await mkdtemp(join(tmpdir(),'editor-check-'))
    const server = createServer(async (req,res) => {
        const file = req.url === '/' ? '/index.html' : req.url
        if (!/^\/[\w./-]+$/.test(file) || file.includes('..')) return res.writeHead(400).end()
        for (const dir of ['/kotlin-webpack/' + target + '/developmentExecutable','/processedResources/' + target + '/main']) {
            const data = await readFile(base + dir + file).catch(() => null)
            if (data) return res.writeHead(200,{'Content-Type':types[extname(file)] || 'application/octet-stream'}).end(data)
        }
        res.writeHead(404).end()
    })
    server.listen(0,'127.0.0.1')
    await once(server,'listening')
    try {
        await exercise(target,server,root)
    } finally {
        server.close()
        await rm(root,{recursive:true,force:true,maxRetries:3})
    }
}
