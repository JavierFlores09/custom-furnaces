package me.javierflores.customfurnaces.resourcepack;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.codec.http.DefaultFullHttpResponse;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaderValues;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpServerCodec;
import io.netty.handler.codec.http.HttpUtil;
import io.netty.handler.codec.http.HttpVersion;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.papermc.paper.network.ChannelInitializeListenerHolder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import me.javierflores.zipbundler.runtime.BundleInfo;
import net.kyori.adventure.key.Key;
import net.minecraft.network.HandlerNames;

public final class ResourcePackHttpServer {

    private static final Key LISTENER_KEY = Key.key("custom_furnaces", "resource_pack_http");
    private static final String DETECTOR_NAME = "custom_furnaces_http_detector";
    private static final String HTTP_CODEC_NAME = "custom_furnaces_http_codec";
    private static final String HTTP_AGGREGATOR_NAME = "custom_furnaces_http_aggregator";
    private static final String HTTP_REQUEST_TIMEOUT_NAME = "custom_furnaces_http_request_timeout";
    private static final String HTTP_HANDLER_NAME = "custom_furnaces_http_handler";
    private static final List<byte[]> HTTP_METHOD_PREFIXES = List.of(
        "GET ", "HEAD ", "POST ", "PUT ", "PATCH ", "DELETE ", "OPTIONS ", "TRACE ", "CONNECT "
    ).stream().map(method -> method.getBytes(StandardCharsets.US_ASCII)).toList();

    private final String path;
    private final String etag;
    private final Path file;
    private final long size;

    public ResourcePackHttpServer(BundleInfo resourcePack, Path file) {
        try {
            this.size = Files.size(file);
        } catch (IOException exception) {
            throw new IllegalArgumentException("Cannot read the extracted resource pack", exception);
        }
        if (resourcePack.size() != this.size) {
            throw new IllegalArgumentException("Extracted resource pack size does not match its bundle metadata");
        }
        this.path = "/" + resourcePack.path().replace('\\', '/');
        this.etag = '"' + resourcePack.sha1() + '"';
        this.file = file.toAbsolutePath().normalize();
    }

    public String path() {
        return this.path;
    }

    public void register() {
        ChannelInitializeListenerHolder.addListener(LISTENER_KEY, this::initializeChannel);
    }

    public void unregister() {
        ChannelInitializeListenerHolder.removeListener(LISTENER_KEY);
    }

    private void initializeChannel(Channel channel) {
        var pipeline = channel.pipeline();
        if (pipeline.get("haproxy-handler") != null) {
            pipeline.addAfter("haproxy-handler", DETECTOR_NAME, new HttpDetector(this));
        } else {
            pipeline.addAfter(HandlerNames.TIMEOUT, DETECTOR_NAME, new HttpDetector(this));
        }
    }

    private void configureHttpPipeline(ChannelHandlerContext context, ByteBuf initialData) {
        var pipeline = context.pipeline();
        pipeline.addAfter(context.name(), HTTP_CODEC_NAME, new HttpServerCodec());
        pipeline.addAfter(HTTP_CODEC_NAME, HTTP_AGGREGATOR_NAME, new HttpObjectAggregator(8192));
        pipeline.addAfter(HTTP_AGGREGATOR_NAME, HTTP_REQUEST_TIMEOUT_NAME, new ReadTimeoutHandler(10));
        pipeline.addAfter(
            HTTP_REQUEST_TIMEOUT_NAME,
            HTTP_HANDLER_NAME,
            new ResourcePackRequestHandler(this.path, this.etag, this.file, this.size)
        );
        pipeline.remove(context.name());
        pipeline.fireChannelRead(initialData);
    }

    private static final class HttpDetector extends ByteToMessageDecoder {

        private final ResourcePackHttpServer server;

        private HttpDetector(ResourcePackHttpServer server) {
            this.server = server;
        }

        @Override
        protected void decode(ChannelHandlerContext context, ByteBuf input, List<Object> output) {
            var prefixState = prefixState(input);
            if (prefixState == PrefixState.INCOMPLETE) {
                return;
            }
            if (prefixState == PrefixState.HTTP) {
                this.server.configureHttpPipeline(context, input.readRetainedSlice(input.readableBytes()));
                return;
            }

            output.add(input.readRetainedSlice(input.readableBytes()));
            context.pipeline().remove(this);
        }

        private static PrefixState prefixState(ByteBuf input) {
            var possibleHttpMethod = false;
            for (var prefix : HTTP_METHOD_PREFIXES) {
                var comparedLength = Math.min(input.readableBytes(), prefix.length);
                var matches = true;
                for (var index = 0; index < comparedLength; index++) {
                    if (input.getByte(input.readerIndex() + index) != prefix[index]) {
                        matches = false;
                        break;
                    }
                }
                if (!matches) {
                    continue;
                }
                if (input.readableBytes() >= prefix.length) {
                    return PrefixState.HTTP;
                }
                possibleHttpMethod = true;
            }
            return possibleHttpMethod ? PrefixState.INCOMPLETE : PrefixState.MINECRAFT;
        }
    }

    private enum PrefixState {
        INCOMPLETE,
        HTTP,
        MINECRAFT
    }

    private static final class ResourcePackRequestHandler extends SimpleChannelInboundHandler<FullHttpRequest> {

        private final String path;
        private final String etag;
        private final Path file;
        private final long size;

        private ResourcePackRequestHandler(String path, String etag, Path file, long size) {
            this.path = path;
            this.etag = etag;
            this.file = file;
            this.size = size;
        }

        @Override
        protected void channelRead0(ChannelHandlerContext context, FullHttpRequest request) {
            if (!request.decoderResult().isSuccess()) {
                this.respond(context, HttpResponseStatus.BAD_REQUEST);
                return;
            }

            var method = request.method();
            if (!method.equals(HttpMethod.GET) && !method.equals(HttpMethod.HEAD)) {
                this.respond(context, HttpResponseStatus.METHOD_NOT_ALLOWED);
                return;
            }
            if (!new QueryStringDecoder(request.uri()).path().equals(this.path)) {
                this.respond(context, HttpResponseStatus.NOT_FOUND);
                return;
            }
            if (this.etag.equals(request.headers().get(HttpHeaderNames.IF_NONE_MATCH))) {
                this.respond(context, HttpResponseStatus.NOT_MODIFIED);
                return;
            }
            if (method.equals(HttpMethod.HEAD)) {
                this.respond(context, HttpResponseStatus.OK);
                return;
            }
            try {
                this.respond(context, HttpResponseStatus.OK, Files.readAllBytes(this.file));
            } catch (IOException exception) {
                this.respond(context, HttpResponseStatus.INTERNAL_SERVER_ERROR);
            }
        }

        private void respond(ChannelHandlerContext context, HttpResponseStatus status) {
            this.respond(context, status, null);
        }

        private void respond(ChannelHandlerContext context, HttpResponseStatus status, byte[] data) {
            var content = data == null ? Unpooled.EMPTY_BUFFER : Unpooled.wrappedBuffer(data);
            var response = new DefaultFullHttpResponse(HttpVersion.HTTP_1_1, status, content);
            response.headers().set(HttpHeaderNames.CONTENT_LENGTH, status.equals(HttpResponseStatus.OK) ? this.size : 0);
            response.headers().set(HttpHeaderNames.CONNECTION, HttpHeaderValues.CLOSE);
            if (status.equals(HttpResponseStatus.OK) || status.equals(HttpResponseStatus.NOT_MODIFIED)) {
                response.headers().set(HttpHeaderNames.ETAG, this.etag);
                response.headers().set(HttpHeaderNames.CACHE_CONTROL, "public, max-age=31536000, immutable");
            }
            if (status.equals(HttpResponseStatus.OK)) {
                response.headers().set(HttpHeaderNames.CONTENT_TYPE, "application/zip");
            }
            if (status.equals(HttpResponseStatus.METHOD_NOT_ALLOWED)) {
                response.headers().set(HttpHeaderNames.ALLOW, "GET, HEAD");
            }
            HttpUtil.setKeepAlive(response, false);
            context.writeAndFlush(response).addListener(ChannelFutureListener.CLOSE);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
            context.close();
        }
    }
}
