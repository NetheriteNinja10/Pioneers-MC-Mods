-- The part of Figura's scripting that works on beta 1.7.3, written for this mod. `host` is what the game gives.
local host = ...
local G = _G
local sin, cos, floor, ceil, sqrt, abs, max, min, pi = math.sin, math.cos, math.floor, math.ceil, math.sqrt, math.abs, math.max, math.min, math.pi
local unpack = table.unpack or unpack

-- anything Figura has that this does not: it can be called and indexed, and does nothing
local function stub(name)
    local s = {}
    return setmetatable(s, {
        __index = function(_, k) host.warn(name .. "." .. tostring(k)) return s end,
        __call = function() return s end,
    })
end

---- vectors
local Vector = {}
local names = { x = 1, y = 2, z = 3, w = 4, r = 1, g = 2, b = 3, a = 4 }
local function new(t) return setmetatable(t, Vector) end
local function isvec(v) return getmetatable(v) == Vector end
Vector.__index = function(v, k)
    local i = names[k]
    if i then return rawget(v, i) end
    local method = rawget(Vector, k)
    if method then return method end
    if type(k) == "string" and #k > 1 and #k <= 4 and k:match("^[xyzwrgba_]+$") then
        local out = {}
        for c in k:gmatch(".") do out[#out + 1] = c == "_" and 0 or rawget(v, names[c]) or 0 end
        return new(out)
    end
end
Vector.__newindex = function(v, k, value) rawset(v, names[k] or k, value) end
local function each(a, b, f)
    local out = {}
    local n = isvec(a) and #a or #b
    for i = 1, n do
        out[i] = f(isvec(a) and (rawget(a, i) or 0) or a, isvec(b) and (rawget(b, i) or 0) or b)
    end
    return new(out)
end
Vector.__add = function(a, b) return each(a, b, function(x, y) return x + y end) end
Vector.__sub = function(a, b) return each(a, b, function(x, y) return x - y end) end
Vector.__mul = function(a, b) return each(a, b, function(x, y) return x * y end) end
Vector.__div = function(a, b) return each(a, b, function(x, y) return x / y end) end
Vector.__mod = function(a, b) return each(a, b, function(x, y) return x % y end) end
Vector.__unm = function(a) return a * -1 end
Vector.__len = function(a) return rawlen(a) end
Vector.__eq = function(a, b)
    if rawlen(a) ~= rawlen(b) then return false end
    for i = 1, rawlen(a) do if rawget(a, i) ~= rawget(b, i) then return false end end
    return true
end
Vector.__tostring = function(a)
    local t = {}
    for i = 1, rawlen(a) do t[i] = string.format("%.4g", rawget(a, i)) end
    return "{" .. table.concat(t, ", ") .. "}"
end
function Vector.lengthSquared(v) local s = 0 for i = 1, rawlen(v) do s = s + v[i] * v[i] end return s end
function Vector.length(v) return sqrt(v:lengthSquared()) end
function Vector.dot(a, b) local s = 0 for i = 1, rawlen(a) do s = s + a[i] * b[i] end return s end
function Vector.cross(a, b) return new { a[2] * b[3] - a[3] * b[2], a[3] * b[1] - a[1] * b[3], a[1] * b[2] - a[2] * b[1] } end
function Vector.copy(v) return new { unpack(v) } end
function Vector.normalized(v) local l = v:length() if l == 0 then return v:copy() end return v / l end
function Vector.normalize(v) local l = v:length() if l ~= 0 then for i = 1, rawlen(v) do v[i] = v[i] / l end end return v end
function Vector.floor(v) return each(v, 0, floor) end
function Vector.ceil(v) return each(v, 0, ceil) end
function Vector.unpack(v) return unpack(v) end
function Vector.toRad(v) return v * (pi / 180) end
function Vector.toDeg(v) return v * (180 / pi) end
function Vector.distanceTo(a, b) return (a - b):length() end
function Vector.set(v, x, y, z, w)
    if isvec(x) then x, y, z, w = x[1], x[2], x[3], x[4] end
    local given = { x, y, z, w }
    for i = 1, rawlen(v) do v[i] = given[i] or 0 end
    return v
end
function Vector.reset(v) for i = 1, rawlen(v) do v[i] = 0 end return v end
function Vector.add(v, ...) local o = select("#", ...) == 1 and ... or new { ... } for i = 1, rawlen(v) do v[i] = v[i] + o[i] end return v end
function Vector.sub(v, ...) local o = select("#", ...) == 1 and ... or new { ... } for i = 1, rawlen(v) do v[i] = v[i] - o[i] end return v end
function Vector.scale(v, s) for i = 1, rawlen(v) do v[i] = v[i] * s end return v end
function Vector.augmented(v, w) local t = { unpack(v) } t[#t + 1] = w or 1 return new(t) end

function vec(x, y, z, w) return new { x or 0, y or 0, z, w } end
vectors = {
    vec = vec,
    vec2 = function(x, y) return new { x or 0, y or 0 } end,
    vec3 = function(x, y, z) return new { x or 0, y or 0, z or 0 } end,
    vec4 = function(x, y, z, w) return new { x or 0, y or 0, z or 0, w or 0 } end,
    hsvToRGB = function(h, s, v)
        if isvec(h) then h, s, v = h[1], h[2], h[3] end
        local i = floor(h * 6) local f = h * 6 - i
        local p, q, t = v * (1 - s), v * (1 - f * s), v * (1 - (1 - f) * s)
        i = i % 6
        if i == 0 then return vec(v, t, p) elseif i == 1 then return vec(q, v, p) elseif i == 2 then return vec(p, v, t)
        elseif i == 3 then return vec(p, q, v) elseif i == 4 then return vec(t, p, v) end
        return vec(v, p, q)
    end,
    hexToRGB = function(s)
        s = s:gsub("#", "")
        return vec(tonumber(s:sub(1, 2), 16) / 255, tonumber(s:sub(3, 4), 16) / 255, tonumber(s:sub(5, 6), 16) / 255)
    end,
}

---- maths Figura adds
math.playerScale = 1
math.worldScale = 1 / 16
function math.lerp(a, b, t) return a + (b - a) * t end
function math.clamp(v, a, b) return min(max(v, a), b) end
function math.round(v) return floor(v + 0.5) end
function math.sign(v) return v > 0 and 1 or v < 0 and -1 or 0 end
function math.map(v, a, b, c, d) return c + (v - a) / (b - a) * (d - c) end
function math.shortAngle(a, b) return (b - a + 180) % 360 - 180 end
function math.lerpAngle(a, b, t) return (a + math.shortAngle(a, b) * t) % 360 end

---- events
local registry = {}
local function event(name)
    local list = {}
    registry[name] = list
    local e = {}
    function e:register(fn, n) list[#list + 1] = { fn = fn, name = n } return self end
    function e:remove(f) for i = #list, 1, -1 do if list[i].fn == f or list[i].name == f then table.remove(list, i) end end return self end
    function e:clear() for i = #list, 1, -1 do list[i] = nil end return self end
    function e:getRegisteredCount(n) local c = 0 for _, x in ipairs(list) do if n == nil or x.name == n then c = c + 1 end end return c end
    return e
end
local made = {}
local function get(k)
    k = string.lower(k)
    made[k] = made[k] or event(k)
    return made[k]
end
events = setmetatable({}, {
    __index = function(_, k) return get(k) end,
    __newindex = function(_, k, fn) get(k):register(fn) end,
})

---- models
local function xyz(x, y, z, d)
    if isvec(x) or type(x) == "table" then return x[1] or d, x[2] or d, x[3] or d end
    return x or d, y or d, z or d
end
local Part = {}
local function setter(name, what, default)
    Part[name] = function(self, x, y, z) host.set(self._id, what, xyz(x, y, z, default)) return self end
end
setter("setRot", "rot", 0)
setter("setPos", "pos", 0)
setter("setScale", "scale", 1)
setter("setOffsetRot", "offsetRot", 0)
setter("setColor", "colour", 1)
Part.rot, Part.pos, Part.scale, Part.offsetRot, Part.color = Part.setRot, Part.setPos, Part.setScale, Part.setOffsetRot, Part.setColor
local function getter(name, what)
    Part[name] = function(self) return new { host.get(self._id, what) } end
end
getter("getRot", "rot")
getter("getPos", "pos")
getter("getScale", "scale")
getter("getPivot", "pivot")
getter("getOriginRot", "originRot")
getter("getOffsetRot", "offsetRot")
getter("getAnimRot", "animRot")
getter("getAnimPos", "animPos")
getter("getColor", "colour")
function Part:setVisible(v) host.set(self._id, "visible", v == nil and nil or (v and true or false)) return self end
Part.visible = Part.setVisible
function Part:getVisible() return host.get(self._id, "visible") end
function Part:setOpacity(a) host.set(self._id, "opacity", a or 1) return self end
Part.opacity = Part.setOpacity
function Part:getOpacity() return host.get(self._id, "opacity") end
function Part:setParentType(t) host.set(self._id, "parent", t) return self end
Part.parentType = Part.setParentType
function Part:getName() return self._name end
function Part:getChildren() local out = {} for i, c in ipairs(self._list) do out[i] = c end return out end
local function partIndex(p, k)
    local method = Part[k]
    if method then return method end
    local child = rawget(p, "_children")[k]
    if child then return child end
    if type(k) == "string" and (k:match("^set") or k:match("^get") or k:match("^new")) then
        host.warn("model part :" .. k)
        return function(self) return self end
    end
end
local function build(node)
    local p = { _id = node.id, _name = node.name, _children = {}, _list = {} }
    for i, c in ipairs(node.children) do
        local child = build(c)
        p._list[i] = child
        if p._children[c.name] == nil then p._children[c.name] = child end
    end
    return setmetatable(p, { __index = partIndex })
end
local modelNodes = host.tree()
local top = { _id = 0, _name = "models", _children = {}, _list = {} }
for i, m in ipairs(modelNodes) do
    local part = build(m)
    top._list[i] = part
    top._children[m.name] = part
end
models = setmetatable(top, { __index = partIndex })

---- animations
local Anim = {}
Anim.__index = function(a, k)
    if Anim[k] then return Anim[k] end
    host.warn("animation :" .. tostring(k))
    return function(self) return self end
end
function Anim:play() host.anim(self._id, "play") return self end
function Anim:stop() host.anim(self._id, "stop") return self end
function Anim:pause() host.anim(self._id, "pause") return self end
function Anim:restart() host.anim(self._id, "stop") host.anim(self._id, "play") return self end
function Anim:setPlaying(v) if v then if not self:isPlaying() then self:play() end else self:stop() end return self end
Anim.playing = Anim.setPlaying
function Anim:isPlaying() return host.anim(self._id, "playing") end
function Anim:isPaused() return host.anim(self._id, "paused") end
function Anim:isStopped() return not self:isPlaying() end
function Anim:setSpeed(v) host.anim(self._id, "speed", v) return self end
Anim.speed = Anim.setSpeed
function Anim:getSpeed() return host.anim(self._id, "getspeed") end
function Anim:setBlend(v) host.anim(self._id, "blend", v) return self end
Anim.blend = Anim.setBlend
function Anim:setTime(v) host.anim(self._id, "time", v) return self end
Anim.time = Anim.setTime
function Anim:getTime() return host.anim(self._id, "gettime") end
function Anim:setLoop(v) host.anim(self._id, "loop", v) return self end
Anim.loop = Anim.setLoop
function Anim:setPriority() return self end
Anim.priority = Anim.setPriority
function Anim:getName() return self._name end
local allAnims, byModel = {}, {}
for _, a in ipairs(host.anims()) do
    local anim = setmetatable({ _id = a.id, _name = a.name }, Anim)
    byModel[a.model] = byModel[a.model] or {}
    byModel[a.model][a.name] = anim
    allAnims[#allAnims + 1] = anim
end
animations = setmetatable({}, { __index = function(_, k)
    if k == "getAnimations" then return function() return allAnims end end
    if k == "getPlaying" then
        return function() local out = {} for _, a in ipairs(allAnims) do if a:isPlaying() then out[#out + 1] = a end end return out end
    end
    if k == "stopAll" then return function(self) for _, a in ipairs(allAnims) do a:stop() end return self end end
    return byModel[k] or {}
end })

---- the game's own model
local function vanilla(key)
    local v = {}
    function v:setVisible(on) host.vanilla(key, on == nil or on and true or false) return self end
    v.visible = v.setVisible
    function v:getVisible() return host.vanillaGet(key) end
    setmetatable(v, { __index = function(_, k) host.warn("vanilla_model." .. key .. ":" .. tostring(k)) return function(self) return self end end })
    return v
end
local parts = {}
vanilla_model = setmetatable({}, { __index = function(_, k)
    parts[k] = parts[k] or vanilla(k)
    return parts[k]
end })

---- the player, the world and the rest
local Player = {}
local function number3(what) return function(_, delta) return new { host.player(what, delta) } end end
Player.getPos = number3("pos")
Player.getVelocity = number3("velocity")
Player.getLookDir = number3("look")
Player.getRot = function(_, delta) local p, y = host.player("rot", delta) return new { p, y } end
for name, what in pairs {
    getBodyYaw = "bodyYaw", isCrouching = "crouching", isSneaking = "crouching", isSprinting = "sprinting",
    isOnGround = "onGround", isInWater = "inWater", isUnderwater = "underwater", isInLava = "inLava",
    isOnFire = "onFire", getHealth = "health", getMaxHealth = "maxHealth", getArmor = "armor", getName = "name",
    getUUID = "uuid", getPose = "pose", isAlive = "alive", isLoaded = "loaded", getEyeHeight = "eyeHeight",
    isSwingingArm = "swinging", getSwingTime = "swingTime", getAir = "air", getFood = "food",
    isGliding = "no", isFlying = "no", isSwimming = "no", isClimbing = "climbing", isRiptideSpinning = "no",
    isUsingItem = "no", isLeftHanded = "no", isSleeping = "sleeping", getDimensionName = "dimension",
} do
    Player[name] = function(_, a) return host.player(what, a) end
end
function Player:getItem(slot)
    local id, count = host.player("item", slot)
    return { id = id, count = count, getName = function() return id end, getCount = function() return count end }
end
function Player:getHeldItem() return self:getItem(1) end
function Player:getEyeY() return self:getEyeHeight() end
function Player:getVehicle() return nil end
player = setmetatable({}, { __index = function(_, k)
    if Player[k] then return Player[k] end
    host.warn("player:" .. tostring(k))
    return function() return nil end
end })
user = player

world = setmetatable({
    getTime = function(a) return host.world("time") end,
    getDayTime = function(a) return host.world("dayTime") end,
    getRainGradient = function() return host.world("rain") end,
    exists = function() return true end,
}, { __index = function(_, k) host.warn("world." .. tostring(k)) return function() return nil end end })

client = setmetatable({
    getFPS = function() return host.world("fps") end,
    getSystemTime = function() return host.world("millis") end,
    isPaused = function() return host.world("paused") end,
    hasResource = function() return false end,
}, { __index = function(_, k) host.warn("client." .. tostring(k)) return function() return nil end end })

local Host = {}
function Host:isHost() return true end
function Host:isAvatarUploaded() return false end
function Host:setActionbar(text) host.actionbar(tostring(text)) return self end
host_api = setmetatable(Host, { __index = function(_, k) host.warn("host:" .. tostring(k)) return function(self) return self end end })
G.host = host_api

particles = setmetatable({
    newParticle = function(_, id, pos, velocity)
        local x, y, z = xyz(pos, nil, nil, 0)
        local vx, vy, vz = xyz(velocity, nil, nil, 0)
        host.particle(tostring(id), x, y, z, vx, vy, vz)
        return stub("particle")
    end,
}, { __index = function(t, k) host.warn("particles." .. tostring(k)) return stub("particles") end })

sounds = setmetatable({
    playSound = function(_, id, pos, volume, pitch)
        local x, y, z = xyz(pos, nil, nil, 0)
        host.sound(tostring(id), x, y, z, volume or 1, pitch or 1)
        return stub("sound")
    end,
}, { __index = function(t, k) host.warn("sounds." .. tostring(k)) return stub("sounds") end })

---- keys
local bindings = {}
keybinds = {}
function keybinds:newKeybind(name, key)
    local b = { name = name, key = key or "key.keyboard.unknown", down = false }
    function b:isPressed() return self.down end
    function b:getKey() return self.key end
    function b:setKey(k) self.key = k return self end
    function b:setOnPress(fn) self.press = fn return self end
    function b:setOnRelease(fn) self.release = fn return self end
    b.onPress, b.onRelease, b.key_ = b.setOnPress, b.setOnRelease, nil
    bindings[#bindings + 1] = b
    return b
end
function keybinds:fromVanilla(name) return self:newKeybind(name, "key.keyboard.unknown") end

local saved = {}
config = {
    save = function(_, k, v) saved[k] = v end,
    load = function(_, k) if k == nil then return saved end return saved[k] end,
    setName = function(self) return self end,
}
pings = {}
action_wheel = stub("action_wheel")
nameplate = stub("nameplate")
renderer = stub("renderer")
textures = stub("textures")
avatar = stub("avatar")
figura = stub("figura")

function printTable(t, depth)
    if type(t) ~= "table" then print(tostring(t)) return end
    for k, v in pairs(t) do print(tostring(k) .. " = " .. tostring(v)) end
end
log = print
printJson = function() end
logJson = printJson

---- what the mod calls
function __fire(name, a, b)
    local list = registry[name]
    if list then for _, e in ipairs(list) do e.fn(a, b) end end
end
function __key(key, down)
    for _, b in ipairs(bindings) do
        if b.key == key then
            b.down = down
            local fn
            if down then fn = b.press else fn = b.release end
            if fn then fn(0, b) end
        end
    end
end
