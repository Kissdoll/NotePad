(() => {
    const params = new URLSearchParams(location.search);
    const compact = params.get('size') === 'mini';
    const requestedCharacter = params.get('model');
    const fallback = document.getElementById('fallback');
    const files = {
        Mark: 'models/Mark/Mark.model3.json',
        Wanko: 'models/Wanko/Wanko.model3.json',
        Hiyori: 'models/Hiyori/Hiyori.model3.json',
        Epsilon: 'models/Epsilon/Epsilon_free.model3.json',
        Chitose: 'models/Chitose/chitose.model3.json',
        Tororo: 'models/Tororo/tororo.model3.json',
        Hijiki: 'models/Hijiki/hijiki.model3.json',
    };
    const mouthParameters = {
        Wanko: 'PARAM_MOUTH_OPEN_Y',
        Mark: 'ParamMouthOpenY',
        Hiyori: 'ParamMouthOpenY',
        Epsilon: 'PARAM_MOUTH_OPEN_Y',
        Chitose: 'PARAM_MOUTH_OPEN_Y',
        Tororo: 'PARAM_MOUTH_OPEN_Y',
        Hijiki: 'PARAM_MOUTH_OPEN_Y',
    };
    const character = Object.prototype.hasOwnProperty.call(files, requestedCharacter)
        ? requestedCharacter : 'Wanko';
    let app, model, pending = 0, speaking = false, active = true;

    function layout() {
        if (!model) return;
        const width = Math.max(1, innerWidth), height = Math.max(1, innerHeight);
        app.renderer.resize(width, height);
        model.anchor.set(0.5, 0.5);
        const bounds = model.internalModel;
        const fit = Math.min(width / bounds.width, height / bounds.height);
        const wanko = character === 'Wanko';
        model.scale.set(fit * (wanko ? 1.42 : compact ? 1.18 : 1.12));
        model.position.set(width / 2, height * (wanko ? 0.32 : 0.47));
    }

    async function select(name) {
        const version = ++pending;
        try {
            const next = await PIXI.live2d.Live2DModel.from(files[name] || files.Wanko, {
                autoInteract: false,
            });
            if (pending !== version) {
                next.destroy({ children: true, texture: true, baseTexture: true });
                return;
            }
            if (model) {
                app.stage.removeChild(model);
                model.destroy({ children: true, texture: true, baseTexture: true });
            }
            model = next;
            app.stage.addChild(model);
            model.internalModel.on('beforeModelUpdate', () => {
                if (speaking && mouthParameters[name]) {
                    const open = 0.24 + 0.17 * Math.sin(performance.now() / 64);
                    model.internalModel.coreModel.setParameterValueById(mouthParameters[name], open);
                }
            });
            layout();
            fallback.hidden = true;
            console.info('NotePad Live2D ready: ' + name);
        } catch (error) {
            console.warn('NotePad Live2D load failed: ' + String(error));
        }
    }

    window.noteAvatar = {
        visible(value) {
            active = value;
            if (app) {
                if (active) app.start();
                else app.stop();
            }
        },
        speak(value) { speaking = value; },
    };

    try {
        app = new PIXI.Application({
            width: innerWidth,
            height: innerHeight,
            resolution: Math.min(devicePixelRatio || 1, 2),
            autoDensity: true,
            backgroundAlpha: 0,
            antialias: !compact,
            powerPreference: 'low-power',
        });
        document.body.appendChild(app.view);
        app.ticker.maxFPS = compact ? 20 : 30;
        if (!active) app.stop();
        addEventListener('resize', layout);
        select(character);
    } catch (error) {
        console.warn('NotePad Live2D unavailable: ' + String(error));
    }
})();
