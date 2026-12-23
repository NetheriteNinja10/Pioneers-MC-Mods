-- what a script must not be able to do, and that one which never ends is stopped
print("io " .. type(io) .. ", os " .. type(os) .. ", luajava " .. type(luajava) .. ", dofile " .. type(dofile)
    .. ", loadfile " .. type(loadfile) .. ", package " .. type(package) .. ", debug " .. type(debug))
print("require outside: " .. tostring(pcall(require, "../../../config/pioneers_beta/avatar")))
print("binary chunk: " .. tostring(load("\27Lua")))
print("vectors " .. tostring(vec(1, 2, 3) * 2 + 1) .. " " .. tostring(vec(3, 4).xy_) .. " " .. tostring(vec(3, 4):length()))
print("require inside: " .. require("lib.words"))
function events.entity_init()
    print("player " .. player:getName() .. " at " .. tostring(player:getPos():floor()) .. " holding " .. player:getItem(1).id)
    host:setActionbar("hello from the probe")
    nameplate.ALL:setText("x")
end
local ticks = 0
function events.tick()
    ticks = ticks + 1
    if ticks == 20 then particles:newParticle("minecraft:flame", player:getPos() + vec(0, 2.2, 0)) end
    if ticks == 40 then
        print("now a loop that never ends")
        pcall(function() while true do end end)
        print("WRONG: the loop was swallowed")
    end
end
