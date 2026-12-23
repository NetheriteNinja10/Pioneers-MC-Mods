-- the Pioneers test avatar
vanilla_model.HELMET:setVisible(false)
animations.model.wag:play()
local ticks = 0
function events.tick()
    ticks = ticks + 1
    if ticks == 20 then
        print("pioneers test avatar ticking")
    end
end
function events.render(delta)
    models.model.Head.jewel:setRot(0, (ticks + delta) * 9, 0)
end
