-- Bootstrap: strip PoB's "#@" header convention which newer LuaJIT
-- misparses as a shebang line-number directive.
local function stripHeader(path)
	local f = io.open(path, "r")
	if not f then return nil end
	local content = f:read("*a")
	f:close()
	if content:sub(1,1) == "#" and content:sub(1,2) ~= "#!" then
		content = content:gsub("^[^\n]*\n", "", 1)
	end
	return content
end

local l_loadfile = loadfile
function loadfile(path, ...)
	local content = stripHeader(path)
	if content then
		return load(content, "@" .. path)
	end
	return l_loadfile(path, ...)
end

local l_dofile = dofile
function dofile(path)
	local chunk, err = loadfile(path)
	if not chunk then error(err, 2) end
	return chunk()
end

arg = {}
dofile("HeadlessWrapper_stripped.lua")
